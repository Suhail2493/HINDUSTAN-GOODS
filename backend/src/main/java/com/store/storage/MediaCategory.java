package com.store.storage;

public enum MediaCategory {
    PRODUCTS("products"),
    VARIANTS("variants"),
    CATEGORIES("categories"),
    BANNERS("banners"),
    REVIEWS("reviews"),
    STORE("store");

    private final String prefix;

    MediaCategory(String prefix) {
        this.prefix = prefix;
    }

    public String getPrefix() {
        return prefix;
    }
}
