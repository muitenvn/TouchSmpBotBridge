package com.touchsmp.client.data;

/**
 * Curated SMP shortcut tabs (upgraded from touch-smp-helper 2.7.3)
 * plus TouchSmpBedrockUI / TouchSmpBotBridge server plugin commands.
 */
public final class ServerShortcuts {
    public static final String[][] TELEPORT_EXTRA = {
        {"/sethome", "sethome"}, {"/home 1", "home 1"}, {"/home 2", "home 2"}, {"/home 3", "home 3"},
        {"/homes", "homes"}, {"/warp crate", "warp crate"}, {"/warp farm", "warp farm"}, {"/warp (DS)", "warp"},
        {"/pwarp", "pwarp"}, {"/wild", "wild"}, {"/top", "top"}, {"/jump", "jump"},
        {"/lobby", "lobby"}, {"/hub", "hub"}, {"/tpdeny", "tpdeny"}, {"/tpcancel", "tpcancel"},
        {"/tptoggle", "tptoggle"}, {"/tpauto", "tpauto"}, {"/delhome", "delhome"}, {"/menu", "menu"}
    };

    public static final String[][] ECONOMY = {
        {"/ec (Ender)", "ec"}, {"/ah (Đấu giá)", "ah"}, {"/shop", "shop"}, {"/sell all", "sell all"},
        {"/fix all", "fix all"}, {"/pv 1", "pv 1"}, {"/pv 2", "pv 2"}, {"/backpack", "backpack"},
        {"/sell hand", "sell hand"}, {"/sell gui", "sell gui"}, {"/bal", "bal"}, {"/baltop", "baltop"},
        {"/craft", "craft"}, {"/anvil", "anvil"}, {"/trash", "trash"}, {"/fix", "fix"},
        {"/worth", "worth"}, {"/trade", "trade"}, {"/bank", "bank"}, {"/market", "market"},
        {"/coinshop", "coinshop"}, {"/points", "points"}, {"/crates", "crates"}, {"/keys", "keys"},
        {"/kit", "kit"}, {"/kits", "kits"}, {"/smithing", "smithing"}, {"/grindstone", "grindstone"},
        {"/stonecutter", "stonecutter"}, {"/condense", "condense"}
    };

    public static final String[][] CLAIM_CLAN = {
        {"/claim", "claim"}, {"/trustlist", "trustlist"}, {"/clan", "clan"}, {"/duel", "duel"},
        {"/bounty", "bounty"}, {"/claimlist", "claimlist"}, {"/subdivide", "subdivide"}, {"/guild", "guild"},
        {"/party", "party"}, {"/team", "team"}, {"/quests", "quests"}, {"/jobs", "jobs"},
        {"/ranks", "ranks"}, {"/rankup", "rankup"}, {"/battlepass", "battlepass"}, {"/island", "island"},
        {"/is home", "is home"}, {"/lands", "lands"}, {"/town", "town"}, {"/f home", "f home"},
        {"/jobs browse", "jobs browse"}, {"/skills", "skills"}, {"/mcmmo", "mcmmo"}, {"/leaderboard", "leaderboard"},
        {"/pets", "pets"}, {"/mounts", "mounts"}, {"/marry", "marry"}, {"/tags", "tags"},
        {"/unclaim", "unclaim"}, {"/abandonclaim", "abandonclaim"}
    };

    public static final String[][] UTILITY = {
        {"/heal", "heal"}, {"/feed", "feed"}, {"/fly", "fly"}, {"/nv (Nhìn đêm)", "nv"},
        {"/daily", "daily"}, {"/rewards", "rewards"}, {"/vote", "vote"}, {"/near", "near"},
        {"/ping", "ping"}, {"/tps", "tps"}, {"/pvp", "pvp"}, {"/afk", "afk"},
        {"/menu", "menu"}, {"/list", "list"}, {"/playtime", "playtime"}, {"/stats", "stats"},
        {"/sit", "sit"}, {"/lay", "lay"}, {"/crawl", "crawl"}, {"/hat", "hat"},
        {"/discord", "discord"}, {"/help", "help"}, {"/rules", "rules"}, {"/bot", "bot"},
        {"UI: Lưới", "tsui mode grid"}, {"UI: Rương", "tsui mode chest"}, {"UI: Dọc", "tsui mode classic"}
    };

    private ServerShortcuts() {
    }
}
