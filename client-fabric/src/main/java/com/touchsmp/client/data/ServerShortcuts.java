package com.touchsmp.client.data;

/**
 * Curated shortcuts: confirmed CrossplaySMP commands first,
 * plus optional templates users can import into Custom Shortcuts if their server has them.
 */
public final class ServerShortcuts {
    /** Commands confirmed active on crossplayvn.seedloaf.gg. */
    public static final String[][] DEFAULT_CONFIRMED = {
        {"Menu Nhanh", "menu"},
        {"Nhà của tôi", "homes"},
        {"Đặt nhà", "sethome"},
        {"TPA", "tpa"},
        {"Đồng ý TPA", "tpaccept"},
        {"Từ chối TPA", "tpadeny"},
        {"RTP", "rtp"},
        {"Về Spawn", "spawn"},
        {"Quay lại", "back"},
        {"Bot Menu", "bot"},
        {"UI: Lưới", "tsui mode grid"},
        {"UI: Rương", "tsui mode chest"},
        {"UI: Dọc", "tsui mode classic"}
    };

    /** Optional SMP templates users can browse & pin via "Mẫu thêm" without cluttering the default view. */
    public static final String[][] OPTIONAL_TEMPLATES = {
        {"/ec", "ec"}, {"/ah", "ah"}, {"/shop", "shop"}, {"/sell all", "sell all"},
        {"/bal", "bal"}, {"/craft", "craft"}, {"/anvil", "anvil"}, {"/trash", "trash"},
        {"/fix all", "fix all"}, {"/heal", "heal"}, {"/feed", "feed"}, {"/fly", "fly"},
        {"/nv", "nv"}, {"/near", "near"}, {"/ping", "ping"}, {"/tps", "tps"},
        {"/claim", "claim"}, {"/trustlist", "trustlist"}, {"/clan", "clan"}, {"/duel", "duel"},
        {"/kit", "kit"}, {"/daily", "daily"}, {"/vote", "vote"}, {"/warp", "warp"},
        {"/wild", "wild"}, {"/sit", "sit"}, {"/list", "list"}, {"/help", "help"},
        {"/zmmenu", "zmmenu"}, {"/lenh", "lenh"}
    };

    private ServerShortcuts() {
    }
}
