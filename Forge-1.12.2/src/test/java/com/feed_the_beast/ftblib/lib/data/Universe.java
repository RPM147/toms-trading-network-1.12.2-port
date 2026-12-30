package com.feed_the_beast.ftblib.lib.data;

import net.minecraft.command.ICommandSender;

public class Universe {
    public final ForgePlayer player = new ForgePlayer();
    public ForgePlayer getPlayer(ICommandSender sender) { return player; }
    public ForgePlayer getPlayer(String name) { throw new AssertionError("Wrong overload"); }
}
