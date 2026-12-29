package com.tencent.qqnt.kernel.nativeinterface;

public final class GroupNotifyMsg {
    public long seq;
    public GroupNotifyMsgType type = GroupNotifyMsgType.UNSPECIFIED;
    public GroupNotifyMsgStatus status = GroupNotifyMsgStatus.KINIT;
    public GroupNotifyGroup group = new GroupNotifyGroup();
    public GroupNotifyUser user1 = new GroupNotifyUser();
    public String postscript = "";

}
