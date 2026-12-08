package com.tencent.qqnt.emotion.api;

import com.tencent.mobileqq.data.Emoticon;
import mqq.app.api.IRuntimeService;

public interface IEmojiManagerService extends IRuntimeService {
    boolean downloadAIOEmoticon(Emoticon emoticon, int type);
}
