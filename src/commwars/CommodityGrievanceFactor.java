package commwars;

import java.awt.Color;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.impl.campaign.intel.events.BaseEventFactor;
import com.fs.starfarer.api.impl.campaign.intel.events.BaseEventIntel;
import com.fs.starfarer.api.impl.campaign.intel.events.BaseFactorTooltip;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI.TooltipCreator;
import com.fs.starfarer.api.util.Misc;

/**
 * One row in the grievance event's factor list: monthly resentment from the
 * player out-competing the faction on a single commodity. Reads the live
 * cause snapshot maintained on the intel by {@link GrievanceManager}.
 */
public class CommodityGrievanceFactor extends BaseEventFactor {

	protected String commodityId;

	public CommodityGrievanceFactor(String commodityId) {
		this.commodityId = commodityId;
	}

	public String getCommodityId() {
		return commodityId;
	}

	protected ShareTracker.Cause getCause(BaseEventIntel intel) {
		if (!(intel instanceof GrievanceEventIntel)) return null;
		return ((GrievanceEventIntel) intel).getCause(commodityId);
	}

	protected String getCommodityName() {
		try {
			return Global.getSettings().getCommoditySpec(commodityId).getName();
		} catch (Throwable t) {
			return commodityId;
		}
	}

	@Override
	public int getProgress(BaseEventIntel intel) {
		ShareTracker.Cause cause = getCause(intel);
		if (cause == null) return 0;
		if (intel instanceof GrievanceEventIntel
				&& (((GrievanceEventIntel) intel).isAccrualSuppressed()
						|| ((GrievanceEventIntel) intel).isGateCapped()
						|| ((GrievanceEventIntel) intel).isVendetta())) {
			return 0;
		}
		return Math.round(cause.weight * CommWarsConfig.clockMult());
	}

	@Override
	public String getProgressStr(BaseEventIntel intel) {
		if (getCause(intel) != null && intel instanceof GrievanceEventIntel
				&& (((GrievanceEventIntel) intel).isAccrualSuppressed()
						|| ((GrievanceEventIntel) intel).isGateCapped())) {
			return NEGATED_FACTOR_PROGRESS;
		}
		return super.getProgressStr(intel);
	}

	@Override
	public boolean shouldShow(BaseEventIntel intel) {
		if (intel instanceof GrievanceEventIntel
				&& ((GrievanceEventIntel) intel).isVendetta()) return false;
		return getCause(intel) != null;
	}

	@Override
	public String getDesc(BaseEventIntel intel) {
		return "Export competition: " + getCommodityName();
	}

	/** Live {player, faction} export share percentages, or null if unreadable. */
	protected int[] liveShares(BaseEventIntel intel) {
		if (!(intel instanceof GrievanceEventIntel)) return null;
		try {
			com.fs.starfarer.api.campaign.FactionAPI faction = ((GrievanceEventIntel) intel).getFaction();
			java.util.List<com.fs.starfarer.api.campaign.econ.MarketAPI> markets =
					Misc.getFactionMarkets(faction, null);
			if (markets.isEmpty()) return null;
			com.fs.starfarer.api.campaign.econ.CommodityOnMarketAPI com =
					markets.get(0).getCommodityData(commodityId);
			if (com == null) return null;
			com.fs.starfarer.api.campaign.econ.CommodityMarketDataAPI cmd = com.getCommodityMarketData();
			return new int[] {
					cmd.getMarketSharePercent(Global.getSector().getPlayerFaction()),
					cmd.getMarketSharePercent(faction) };
		} catch (Throwable t) {
			return null;
		}
	}

	@Override
	public TooltipCreator getMainRowTooltip(final BaseEventIntel intel) {
		return new BaseFactorTooltip() {
			@Override
			public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, Object tooltipParam) {
				Color h = Misc.getHighlightColor();
				ShareTracker.Cause cause = getCause(intel);
				String factionName = "This faction";
				boolean plural = false;
				if (intel instanceof GrievanceEventIntel) {
					com.fs.starfarer.api.campaign.FactionAPI faction = ((GrievanceEventIntel) intel).getFaction();
					factionName = Misc.ucFirst(faction.getDisplayNameWithArticle());
					plural = "are".equals(faction.getDisplayNameIsOrAre());
				}
				if (cause == null) {
					tooltip.addPara("Your polity's exports of " + getCommodityName().toLowerCase()
							+ " no longer significantly threaten this faction's market position.", 0f);
					return;
				}
				tooltip.addPara(factionName + " " + (plural ? "see" : "sees") + " your polity's exports of "
						+ getCommodityName().toLowerCase() + " as a direct assault on one of "
						+ (plural ? "their" : "its") + " core markets. "
						+ "Your sector export share is %s, against their %s.",
						0f, h, cause.playerShare + "%", cause.factionShare + "%");
				// the figures above are the snapshot from the last assessment
				// tick; if the live market has moved since (a raid, a
				// disruption, a new colony), say so rather than letting the
				// player think the mod is lying about the numbers
				int[] live = liveShares(intel);
				if (live != null && (live[0] != cause.playerShare || live[1] != cause.factionShare)) {
					tooltip.addPara("Assessed every %s days. Current figures: your share %s, theirs %s "
							+ "- the grievance will be re-assessed on those at the next review.",
							10f, h, "" + Math.round(Math.max(1f, CommWarsConfig.tickDays())),
							live[0] + "%", live[1] + "%");
				}
				if (CommWarsConfig.debugMode()) {
					tooltip.addPara("DEBUG: weight = weightMult %s x (playerShare %s / factionShare %s) "
							+ "= %s (cap %s), clockMult %s, monthly %s",
							10f, h,
							"" + CommWarsConfig.weightMult(), "" + cause.playerShare, "" + cause.factionShare,
							"" + Misc.getRoundedValueMaxOneAfterDecimal(cause.weight),
							"" + CommWarsConfig.maxMonthlyPerCommodity(),
							"" + CommWarsConfig.clockMult(),
							"" + getProgress(intel));
				}
			}
		};
	}
}
