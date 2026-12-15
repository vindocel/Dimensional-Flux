package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.NetworkMember;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.client.gui.ResponseNotice;

import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.connection.NetworkView;
import dimensionalflux.common.integration.FtbTeamsCompat;
import dimensionalflux.register.ClientMessages;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import steelframe.api.bind.Bind;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;
import steelframe.api.widget.PagedList;
import steelframe.api.widget.Selector;
import steelframe.api.widget.Toggle;

/**
 * Members: the linked network in a glass header, the FTB Teams and /team sharing cards (one card with a three-cell
 * selector while both are offered), and the players: online server players and players with a rule, each with their
 * face, presence, name and role. A click on a player other than the owner opens Player Access.
 */
final class MembersWindow {

    private static final int W = 224, H = 181, X = 12, CONTENT_W = W - 24, TEAM_Y = 36, TEAM_H = 34, TEAM_STEP = TEAM_H + 5;
    private static final int SORT_W = 102, ROW_H = 21;
    private static final int CELL_SCOREBOARD = 0, CELL_NONE = 1, CELL_FTB = 2;

    private final DeviceScreen screen;
    private ListSort sort = ListSort.ID;
    /** Why the server refused the last change of team sharing, written in the status line of its card. */
    private final ResponseNotice teamNotice = new ResponseNotice();
    private boolean noticeOnScoreboard;
    private boolean teamPending;
    /** The Player Access windows opened from this list. */
    final java.util.Set<String> accessWindows = new java.util.HashSet<>();

    private MembersWindow(DeviceScreen screen) {
        this.screen = screen;
        screen.whileOpen("member", 60, () -> {
            if (network().isValid() && accessWindows.stream().noneMatch(screen::isWindowOpen)) {
                ClientMessages.updateNetwork(screen.token(), network(), NetworkView.MEMBERS);
            }
        });
        screen.onResponse(DimensionalConstants.REQUEST_TEAM_SHARING, code -> {
            // no toast: the card writes the reason of a refusal in its own status line
            teamNotice.show(code);
            teamPending = false;
        });
    }

    static Window create(DeviceScreen screen) {
        MembersWindow window = new MembersWindow(screen);
        return Window.of("member", Component.literal(EnumNavigationTab.TAB_MEMBER.getTranslatedName()), W, H)
                .opensAtTop(DeviceScreen.TAB_WINDOW_TOP)
                .content(window::content)
                .sizeWhen((w, h) -> window.network().isValid() ? new Window.Size(W, H) : Prompt.size(EnumNavigationTab.TAB_SELECTION))
                .refreshWhen(window::layoutKey)
                .pinnable();
    }

    private DimensionalNetwork network() {
        return screen.network();
    }

    private AccessLevel viewer() {
        return network().getPlayerAccess(screen.player());
    }

    /** The team rows and switches the layout was built for; a change lays the window out again. */
    private String layoutKey() {
        return network().isValid() + "/" + teamRows() + "/" + combinedTeams() + "/" + viewer().canEdit() + "/"
                + showTeamSharing() + "/" + showScoreboardSharing();
    }

    // ---- teams ----

    private boolean showTeamSharing() {
        return network().isValid() && network().isFtbTeamsAvailable() && FtbTeamsCompat.isAvailable();
    }

    private boolean isSharing() {
        return network().getSharedTeam() != null;
    }

    private boolean showScoreboardSharing() {
        return network().isValid() && (isScoreboardSharing() || viewer().canEdit() && ownerTeam() != null);
    }

    @Nullable
    private String ownerTeam() {
        var level = Minecraft.getInstance().level;
        NetworkMember owner = network().getMemberByUUID(network().getOwnerUUID());
        if (level == null || owner == null) return null;
        var team = level.getScoreboard().getPlayersTeam(owner.getCachedName());
        return team == null ? null : team.getName();
    }

    private boolean isScoreboardSharing() {
        return network().getScoreboardTeam() != null;
    }

    private int teamRows() {
        return combinedTeams() ? 1 : (showTeamSharing() ? 1 : 0) + (showScoreboardSharing() ? 1 : 0);
    }

    private boolean combinedTeams() {
        return showTeamSharing() && showScoreboardSharing();
    }

    private int teamCell() {
        return isSharing() ? CELL_FTB : isScoreboardSharing() ? CELL_SCOREBOARD : CELL_NONE;
    }

    private void chooseTeam(int cell) {
        if (cell < 0 || cell == teamCell() || teamPending) return;
        teamNotice.clear();
        noticeOnScoreboard = false;
        if (isSharing() && cell != CELL_FTB) ClientMessages.setTeamSharing(screen.token(), network(), false);
        if (isScoreboardSharing() && cell != CELL_SCOREBOARD) ClientMessages.setScoreboardSharing(screen.token(), network(), false);
        if (cell == CELL_FTB) ClientMessages.setTeamSharing(screen.token(), network(), true);
        else if (cell == CELL_SCOREBOARD) ClientMessages.setScoreboardSharing(screen.token(), network(), true);
        teamPending = true;
    }

    private String sharingStatus() {
        UUID team = network().getSharedTeam();
        if (team == null) return DimensionalTranslate.FTB_TEAM_OFF.get();
        String name = FtbTeamsCompat.partyName(team);
        return name == null ? DimensionalTranslate.FTB_TEAM_ON.get() : name;
    }

    private String scoreboardStatus() {
        String team = network().getScoreboardTeam();
        return team == null ? DimensionalTranslate.SCOREBOARD_TEAM_OFF.get() : team;
    }

    private int scoreboardY() {
        return TEAM_Y + (showTeamSharing() ? TEAM_STEP : 0);
    }

    // ---- layout ----

    private void content(Panel panel) {
        if (!network().isValid()) {
            Prompt.build(screen, panel, DimensionalTranslate.ERROR_NO_SELECTED, EnumNavigationTab.TAB_SELECTION);
            return;
        }
        int listY = 60 + teamRows() * TEAM_STEP;
        boolean owner = viewer().canEdit();
        int switchX = X + CONTENT_W - DfStyle.SWITCH_WIDTH - 8;
        panel.paint(c -> paintCards(c, listY));
        if (combinedTeams()) {
            int width = DfStyle.cellsWidth(3);
            panel.add(Selector.of(Bind.of(this::teamCell, this::chooseTeam), 3)
                    .cellTips(DimensionalTranslate.TEAM_CHOOSE_SCOREBOARD.getComponent(),
                            DimensionalTranslate.TEAM_CHOOSE_NONE.getComponent(), DimensionalTranslate.TEAM_CHOOSE_FTB.getComponent())
                    .cellColor(CELL_NONE, 0x9EADB5)
                    .disabledWhen(() -> !owner || teamPending, DimensionalTranslate.NO_PERMISSION.getComponent()),
                    X + CONTENT_W - width - 8, TEAM_Y + (TEAM_H - DfStyle.SWITCH_HEIGHT) / 2);
        } else if (showTeamSharing() && owner) {
            panel.add(Toggle.of(Bind.of(this::isSharing, on -> {
                        teamNotice.clear();
                        noticeOnScoreboard = false;
                        teamPending = true;
                        ClientMessages.setTeamSharing(screen.token(), network(), on);
                    })).tooltip(() -> List.of(Component.literal(sharingStatus()), (isSharing() ? DimensionalTranslate.FTB_TEAM_STOP
                            : DimensionalTranslate.FTB_TEAM_SHARE).makeComponent()))
                    .disabledWhen(() -> teamPending, Component.empty()),
                    switchX, TEAM_Y + (TEAM_H - DfStyle.SWITCH_HEIGHT) / 2);
        }
        if (!combinedTeams() && showScoreboardSharing() && owner) {
            panel.add(Toggle.of(Bind.of(this::isScoreboardSharing, on -> {
                        teamNotice.clear();
                        noticeOnScoreboard = true;
                        teamPending = true;
                        ClientMessages.setScoreboardSharing(screen.token(), network(), on);
                    })).tooltip(() -> List.of((isScoreboardSharing() ? DimensionalTranslate.SCOREBOARD_TEAM_STOP
                            : DimensionalTranslate.SCOREBOARD_TEAM_SHARE).makeComponent()))
                    .disabledWhen(() -> teamPending || !isScoreboardSharing() && ownerTeam() == null, Component.empty()),
                    switchX, scoreboardY() + (TEAM_H - DfStyle.SWITCH_HEIGHT) / 2);
        }
        panel.add(Button.text(() -> Component.literal(DimensionalTranslate.SORT_BY.get() + ": " + sort.getTranslatedName()),
                () -> sort = sort.next()).onRightClick(() -> sort = sort.previous()).size(SORT_W, 17), X + CONTENT_W - SORT_W, listY - 23);
        panel.add(PagedList.of(this::members, ROW_H).rowGap(1).compactPages()
                .rowColor(this::teamColor)
                .rows(this::paintRow)
                .rowTooltip(member -> List.of(
                        DimensionalTranslate.USERNAME.makeComponent().append(": " + member.getCachedName()),
                        DimensionalTranslate.ACCESS.makeComponent().append(": " + roleName(member)),
                        Component.literal(status(member))))
                .onClick(member -> {
                    if (canOpen(member)) screen.openWindow(PlayerAccess.window(this, member));
                })
                .size(CONTENT_W, H - 2 - listY), X, listY);
    }

    private void paintCards(Canvas c, int listY) {
        int x = X;
        c.glass(x, 6, CONTENT_W, 21);
        c.fill(x + 3, 9, x + 6, 24, 0xFF000000 | network().getNetworkColor());
        c.scrollingText(network().getNetworkName(), x + 12, 13, CONTENT_W - 19, c.theme().accent().displayText());
        if (combinedTeams()) {
            String title, status;
            switch (teamCell()) {
                case CELL_FTB -> {
                    title = "FTB Teams";
                    status = sharingStatus();
                }
                case CELL_SCOREBOARD -> {
                    title = DimensionalTranslate.SCOREBOARD_TEAM.get();
                    status = scoreboardStatus();
                }
                default -> {
                    title = DimensionalTranslate.TEAM_CHOOSE.get();
                    status = DimensionalTranslate.TEAM_CHOOSE_HINT.get();
                }
            }
            card(c, TEAM_Y, title, status, false, CONTENT_W - 38 - DfStyle.cellsWidth(3) - 8);
        } else if (showTeamSharing()) {
            card(c, TEAM_Y, "FTB Teams", sharingStatus(), false, CONTENT_W - 38 - (viewer().canEdit() ? DfStyle.SWITCH_WIDTH + 8 : 0));
        }
        if (!combinedTeams() && showScoreboardSharing()) {
            card(c, scoreboardY(), DimensionalTranslate.SCOREBOARD_TEAM.get(), scoreboardStatus(), true,
                    CONTENT_W - 38 - (viewer().canEdit() ? DfStyle.SWITCH_WIDTH + 8 : 0));
        }
        int heading = c.theme().headingColor();
        c.scrollingText(DimensionalTranslate.MEMBER_PLAYERS.get(), x, listY - 18, CONTENT_W - SORT_W - 8, heading);
        c.fill(x, listY - 3, x + CONTENT_W, listY - 2, heading);
    }

    private void card(Canvas c, int y, String title, String status, boolean scoreboardCard, int textWidth) {
        c.glass(X, y, CONTENT_W, TEAM_H);
        c.icon(DfStyle.Icon.MEMBERS.icon, X + 8, y + 9, 0xFFFFFFFF);
        c.scrollingText(title, X + 30, y + 6, textWidth, c.theme().accent().displayText());
        String refused = noticeOnScoreboard == scoreboardCard ? teamNotice.text() : null;
        c.scrollingText(refused != null ? refused : status, X + 30, y + 19, textWidth,
                refused != null ? ResponseNotice.GLASS_COLOR : c.theme().accent().displayLabel());
    }

    // ---- players ----

    private List<NetworkMember> members() {
        List<NetworkMember> rows = new ArrayList<>(network().getAllMembers());
        Comparator<NetworkMember> order = Comparator.comparing(this::shownAccess);
        rows.sort(sort == ListSort.NAME ? order.thenComparing(NetworkMember::getCachedName)
                : order.thenComparing(NetworkMember::getPlayerUUID));
        return rows;
    }

    private int teamColor(NetworkMember member) {
        var minecraft = Minecraft.getInstance();
        var team = minecraft.level == null ? null : minecraft.level.getScoreboard().getPlayersTeam(member.getCachedName());
        //? if >=26.3 {
        /*Integer color = team == null ? null : team.getColor().map(net.minecraft.world.scores.TeamColor::rgb).orElse(null);
        *///?} else {
        Integer color = team == null ? null : team.getColor().getColor();
        //?}
        return color == null ? 0x798488 : color;
    }

    private void paintRow(Canvas c, NetworkMember member, int x, int y, int width, int height, boolean hovered) {
        if (hovered) c.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0x20FFFFFF);
        DfStyle.playerFace(c.graphics(), member.getPlayerUUID(), x + 2, y + 2, 16);
        c.fill(x + 13, y + 13, x + 19, y + 19, 0xFF263136);
        c.fill(x + 14, y + 14, x + 18, y + 18, member.isOnline() ? 0xFF7FDB91 : 0xFF9BA4AB);
        int textX = x + 24;
        int textRight = x + width - 4 - (canOpen(member) ? DfStyle.ACTION_BUTTON_SIZE + 6 : 0);
        boolean teamMember = isOnSharedTeam(member);
        int textWidth = textRight - textX - (teamMember ? 24 : 0);
        c.scrollingText(member.getCachedName(), textX, y + 1, textWidth, c.theme().readable(DfStyle.TEXT));
        int roleColor = shownAccess(member) == AccessLevel.BLOCKED ? c.theme().readable(DfStyle.TEXT_MUTED) : c.theme().inputColor();
        c.scrollingText(roleName(member), textX, y + 11, textWidth, roleColor);
        if (teamMember) {
            c.scrollingText("FTB", textRight - 19, y + (height - 9) / 2, 19, c.theme().headingColor());
        }
        if (canOpen(member)) {
            DfStyle.actionButton(c.graphics(), DfStyle.Icon.EDIT, x + width - DfStyle.ACTION_BUTTON_SIZE - 4,
                    y + (height - DfStyle.ACTION_BUTTON_SIZE) / 2, hovered, false, false);
        }
    }

    private boolean canOpen(NetworkMember member) {
        return !network().getOwnerUUID().equals(member.getPlayerUUID());
    }

    AccessLevel shownAccess(NetworkMember member) {
        if (hasTeamAccess(member) || member.isListedOnly() && member.getAccessLevel() == AccessLevel.BLOCKED
                && network().getSecurityLevel() == SecurityLevel.PUBLIC) {
            return AccessLevel.USER;
        }
        return member.getAccessLevel();
    }

    String roleName(NetworkMember member) {
        AccessLevel access = shownAccess(member);
        return member.isListedOnly() && access == AccessLevel.BLOCKED ? DimensionalTranslate.MEMBER_NO_ACCESS.get() : access.getName();
    }

    private boolean hasTeamAccess(NetworkMember member) {
        return member.isListedOnly() && member.getAccessLevel() == AccessLevel.BLOCKED
                && (member.hasTeamAccess() || isOnSharedTeam(member));
    }

    private boolean isOnSharedTeam(NetworkMember member) {
        UUID sharedTeam = network().getSharedTeam();
        return sharedTeam != null && sharedTeam.equals(FtbTeamsCompat.clientParty(member.getPlayerUUID()));
    }

    String status(NetworkMember member) {
        String online = (member.isOnline() ? DimensionalTranslate.MEMBER_ONLINE : DimensionalTranslate.MEMBER_OFFLINE).get();
        if (isOnSharedTeam(member)) online += " • FTB Teams";
        if (member.hasRole() && !member.isBlocked()) return online + " • " + DimensionalTranslate.MEMBER_DIRECT_ACCESS.get();
        return online;
    }

    DeviceScreen screen() {
        return screen;
    }

    DimensionalNetwork currentNetwork() {
        return network();
    }
}
