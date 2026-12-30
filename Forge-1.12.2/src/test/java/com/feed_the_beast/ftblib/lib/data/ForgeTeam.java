package com.feed_the_beast.ftblib.lib.data;

import com.feed_the_beast.ftblib.lib.EnumTeamStatus;

public class ForgeTeam {
    public boolean hasStatus(ForgePlayer player, EnumTeamStatus status) {
        return status == EnumTeamStatus.MEMBER && player.member;
    }
}
