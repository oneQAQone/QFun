package com.tencent.qqnt.pluspanel.data.appinfo;

public abstract class PlusPanelAppInfo {

    public PlusPanelAppInfo(int uinType) { }

    public abstract int getAppID();
    public abstract int defaultDrawableID();
    public abstract String getTitle();

    public final void setUrl(String url) { }
}