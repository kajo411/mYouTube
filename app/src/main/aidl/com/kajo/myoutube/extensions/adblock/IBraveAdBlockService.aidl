package com.kajo.myoutube.extensions.adblock;

interface IBraveAdBlockService {
    boolean isReady();
    boolean shouldBlock(String requestUrl, String documentUrl, String acceptHeader);
}
