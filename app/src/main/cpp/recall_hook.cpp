#include "recall_hook.h"

#include <android/log.h>
#include <atomic>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <optional>
#include <vector>

#include <dobby.h>

#define LOG_TAG "QFunRecall"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace qfun {
namespace {

std::atomic<bool> g_installed{false};

void EmptyC2cRecallCallback(void*, void*, void*, int) {}
void EmptyGroupRecallCallback(void*, void*, void*, int) {}

struct ScanTarget {
    const char* name;
    std::vector<uint8_t> sequence;
    std::vector<uint8_t> mask;
    std::vector<int64_t> offsets;
};

bool IsStpX29X30SpImm(const uint8_t* p) {
    uint32_t inst;
    std::memcpy(&inst, p, sizeof(inst));
    constexpr uint32_t kMask = (0xFFu << 24) | (0xC0u << 16) | (0x7Fu << 8) | 0xFFu;
    constexpr uint32_t kExpected = (0xA9u << 24) | (0x80u << 16) | (0x7Bu << 8) | 0xFDu;
    return (inst & kMask) == kExpected;
}

std::optional<uint64_t> ScanPattern(const uint8_t* base, size_t size, const ScanTarget& target) {
    const size_t n = target.sequence.size();
    for (size_t i = 0; i + n <= size; i += 4) {
        bool hit = true;
        for (size_t j = 0; j < n; ++j) {
            if (target.mask[j] && base[i + j] != target.sequence[j]) {
                hit = false;
                break;
            }
        }
        if (!hit) continue;
        for (int64_t off : target.offsets) {
            int64_t rva = static_cast<int64_t>(i) + off;
            if (rva < 0 || static_cast<size_t>(rva + 4) > size) continue;
            if (IsStpX29X30SpImm(base + rva)) {
                LOGI("%s found seq@%zu candidate@%lld (0x%llx)", target.name, i,
                     static_cast<long long>(rva), static_cast<unsigned long long>(rva));
                return static_cast<uint64_t>(rva);
            }
        }
    }
    return std::nullopt;
}

bool FindKernelExecSegment(uintptr_t& img_base, uintptr_t& img_end) {
    FILE* fp = fopen("/proc/self/maps", "r");
    if (!fp) return false;

    char line[512];
    bool found = false;
    while (fgets(line, sizeof(line), fp)) {
        if (strstr(line, "libkernel.so") == nullptr) continue;
        if (strstr(line, "r-xp") == nullptr) continue;
        unsigned long start = 0, end = 0;
        if (sscanf(line, "%lx-%lx", &start, &end) == 2) {
            img_base = static_cast<uintptr_t>(start);
            img_end = static_cast<uintptr_t>(end);
            found = true;
            break;
        }
    }
    fclose(fp);
    return found;
}

}

bool InstallRecallHook(unsigned long long versionCode) {
    bool expected = false;
    if (!g_installed.compare_exchange_strong(expected, true)) {
        LOGI("already installed");
        return true;
    }

#if !defined(__aarch64__)
    LOGE("recall hook requires arm64");
    g_installed = false;
    return false;
#endif

    uintptr_t img_base = 0, img_end = 0;
    if (!FindKernelExecSegment(img_base, img_end) || img_base == 0 || img_end <= img_base) {
        LOGE("libkernel.so exec segment not found");
        g_installed = false;
        return false;
    }

    const uint8_t* base = reinterpret_cast<const uint8_t*>(img_base);
    const size_t size = static_cast<size_t>(img_end - img_base);

    constexpr uint64_t kVersion_9_2_20 = 11650;

    ScanTarget targetC2c{
        "RecallC2cSysMsg",
        {0x09, 0x8d, 0x40, 0xf8, 0x00, 0x03, 0x00, 0xaa, 0x21, 0x00, 0x80, 0x52,
         0xf3, 0x03, 0x02, 0xaa, 0x29, 0x00, 0x40, 0xf9},
        {0xff, 0xff, 0xff, 0xff, 0x00, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff,
         0xff, 0xff, 0xff, 0xff, 0xff, 0x00, 0xff, 0xff},
        {-0x20, -0x24, -0x28, -0x3c}
    };

    ScanTarget targetGroup;
    if (versionCode >= kVersion_9_2_20) {
        targetGroup = ScanTarget{
            "RecallGroupSysMsg",
            {0x09, 0x8d, 0x40, 0xf8, 0x29, 0x95, 0x40, 0xf9, 0x00, 0x00, 0x00, 0x94,
             0x00, 0x04, 0x00, 0x36, 0x00, 0x02, 0x40, 0xf9, 0x61, 0x00, 0x80, 0x52},
            {0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0x00, 0x00, 0xff, 0xff,
             0x00, 0xff, 0xff, 0xff, 0x00, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff},
            {-0x44}
        };
    } else {
        targetGroup = ScanTarget{
            "RecallGroupSysMsg",
            {0x28, 0x00, 0x40, 0xf9, 0x61, 0x00, 0x80, 0x52, 0x09, 0x8d, 0x40, 0xf8,
             0x29, 0x00, 0x40, 0xf9},
            {0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff,
             0xff, 0x00, 0xff, 0xff},
            {-0x18, -0x24, -0x28}
        };
    }

    auto offC2c = ScanPattern(base, size, targetC2c);
    auto offGroup = ScanPattern(base, size, targetGroup);

    if (!offC2c && !offGroup) {
        LOGE("both Recall signatures not found, version=%llu", versionCode);
        g_installed = false;
        return false;
    }

    int hooked = 0;
    if (offC2c) {
        void* fn = reinterpret_cast<void*>(img_base + *offC2c);
        if (DobbyHook(fn, reinterpret_cast<void*>(&EmptyC2cRecallCallback), nullptr) == RT_SUCCESS) {
            LOGI("RecallC2cSysMsg hooked @%llx", static_cast<unsigned long long>(*offC2c));
            ++hooked;
        } else {
            LOGE("DobbyHook c2c failed");
        }
    }
    if (offGroup) {
        void* fn = reinterpret_cast<void*>(img_base + *offGroup);
        if (DobbyHook(fn, reinterpret_cast<void*>(&EmptyGroupRecallCallback), nullptr) == RT_SUCCESS) {
            LOGI("RecallGroupSysMsg hooked @%llx", static_cast<unsigned long long>(*offGroup));
            ++hooked;
        } else {
            LOGE("DobbyHook group failed");
        }
    }

    if (hooked == 0) g_installed = false;
    return hooked > 0;
}

}
