package com.feed_the_beast.ftbutilities;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;

public class FTBUtilitiesPermissions {
    public static boolean allowed;
    public static boolean hasBlockInteractionPermission(EntityPlayer player, Block block) { return allowed; }
}
