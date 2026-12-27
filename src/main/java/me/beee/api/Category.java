package me.beee.api;

public enum Category {
    COMBAT("Combat"),
    MOVEMENT("Movement"),
    RENDER("Render"),
    PLAYER("Player"),
    EXPLOIT("Exploit"),
    MISC("Misc"),
    CLIENT("Client"),
    HUD("HUD"),
    AUTOMATIC("Automatic");

    private final String name;

    Category(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }
}
