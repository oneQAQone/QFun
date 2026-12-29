package com.tencent.qqnt.kernel.nativeinterface;

public final class GroupNotifyOperateMsg {
    public int operateSource;
    public GroupNotifyOperateType operateType = GroupNotifyOperateType.KUNSPECIFIED;
    public GroupNotifyTargetMsg targetMsg = new GroupNotifyTargetMsg();

}
