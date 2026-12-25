package com.shoujie.app;

interface IAccessibilityRepair {
    // Reserved by the Shizuku server to destroy a user service.
    void destroy() = 16777114;

    String repairAccessibility(String component) = 2;
}
