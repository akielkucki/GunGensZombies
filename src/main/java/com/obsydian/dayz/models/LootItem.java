package com.obsydian.dayz.models;

public class LootItem {
    private String b64item;
    private int chance;
    private Rarity rarity;
    public LootItem(String b64item, int chance, Rarity rarity) {
        this.b64item = b64item;
        this.chance = chance;
        this.rarity = rarity;
    }

    public String getB64item() {
        return b64item;
    }

    public void setB64item(String b64item) {
        this.b64item = b64item;
    }

    public int getChance() {
        return chance;
    }

    public void setChance(int chance) {
        this.chance = chance;
    }

    public Rarity getRarity() {
        return rarity;
    }

    public void setRarity(Rarity rarity) {
        this.rarity = rarity;
    }
}
