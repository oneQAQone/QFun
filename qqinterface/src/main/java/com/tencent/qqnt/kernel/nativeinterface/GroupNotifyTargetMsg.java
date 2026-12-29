package com.tencent.qqnt.kernel.nativeinterface;

public final class GroupNotifyTargetMsg {
    public long groupCode;
    public long seq;
    public GroupNotifyMsgType type = GroupNotifyMsgType.UNSPECIFIED;
    public String postscript = "";

}
