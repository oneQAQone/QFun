package com.tencent.qqnt.emotion.api;

import com.tencent.mobileqq.data.MarkFaceMessage;
import com.tencent.mobileqq.emoticonview.EmoticonInfo;
import mqq.app.api.IRuntimeService;

public interface IEmoticonManagerService extends IRuntimeService {
    EmoticonInfo syncGetEmoticonInfo(MarkFaceMessage msg);
}
