package me.sfclog.tongmonv2.model;

public enum SectRelation {
    ALLY("&#8CC9FB&lLiên Minh"),
    NEUTRAL("&7Trung Lập"),
    ENEMY("&#FF8FA3&lĐối Địch");

    private final String display;

    SectRelation(String display) {
        this.display = display;
    }

    public String getDisplay() {
        return display;
    }
}
