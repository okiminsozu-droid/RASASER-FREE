package com.rasaser.free.arinmax;
interface ICacheOnlyService {
    int capability() = 0;
    int clearCache(String packageName) = 1;
    int trimCache(long requestedBytes) = 2;
    void destroy() = 16777114;
}
