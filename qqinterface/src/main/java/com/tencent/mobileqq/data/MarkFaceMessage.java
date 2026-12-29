package com.tencent.mobileqq.data;

import com.tencent.qqnt.kernel.nativeinterface.MarketFaceSupportSize;

import java.util.ArrayList;

public class MarkFaceMessage {
    public int dwMSGItemType;
    public int cFaceInfo;
    public int dwTabID;
    public int cSubType;
    public int mediaType;
    public int imageWidth;
    public int imageHeight;
    public String faceName;
    public byte[] sbufID;
    public byte[] sbfKey;
    public byte[] mobileparam;
    public int copywritingType;
    public long beginTime;
    public long endTime;
    public boolean isAPNG;
    public boolean hasIpProduct;
    public ArrayList<Integer> voicePrintItems;
    public String copywritingContent;
    public String jumpUrl;
    public String backColor;
    public String volumeColor;
    public ArrayList<MarketFaceSupportSize> supportSize;
    public ArrayList<MarketFaceSupportSize> apngSupportSize;
}
