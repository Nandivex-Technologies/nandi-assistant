package com.nandi.assistant.ui

import com.nandi.assistant.ui.icons.NandiIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.R
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.license.LicenseProfile
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiSelectedBg
import com.nandi.assistant.ui.theme.NandiSurfaceElevated
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextSecondary

/** Every page of the app, all reachable from the left menu. */
enum class NavPage(val label: String, val icon: ImageVector) {
    HOME("Home", NandiIcons.Home),
    KNOWLEDGE("Knowledge", NandiIcons.DocumentOutline),
    SETTINGS("Settings", NandiIcons.Settings),
    HELP("Help & Support", NandiIcons.Help),
    LEGAL("Privacy & Terms", NandiIcons.Lock),
    ABOUT("About", NandiIcons.Info),
    /** Opened from the owner's card at the bottom of the menu. */
    PROFILE("Profile", NandiIcons.Person)
}

/** Height of the slim bar at the top of every page. */
val AppTopBarHeight = 56.dp

private val RowHeight = 48.dp

/** The left menu: app mark and name on top, the pages, and the owner's card at the bottom. */
@Composable
fun AppDrawerContent(
    selected: NavPage,
    assistantName: String,
    updateBadge: Boolean,
    profile: LicenseProfile?,
    ownerName: String?,
    onSelect: (NavPage) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxHeight().padding(horizontal = 14.dp, vertical = 18.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            DrawerHeader(assistantName)
            Spacer(Modifier.height(24.dp))
            NavPage.entries.filter { it != NavPage.PROFILE }.forEach { page ->
                NavRow(page, page == selected, badge = page == NavPage.ABOUT && updateBadge) { onSelect(page) }
            }
        }
        AccountFooter(profile, ownerName, selected == NavPage.PROFILE) { onSelect(NavPage.PROFILE) }
    }
}

/** The owner's card at the foot of the menu: one tap opens the Profile page. */
@Composable
private fun AccountFooter(profile: LicenseProfile?, ownerName: String?, selected: Boolean, onClick: () -> Unit) {
    val name = profile?.name ?: ownerName
    // "left" is dropped here so the plan and the days fit on the card's one line.
    val line = profile?.let { "${it.planName} · ${it.timeLeft(System.currentTimeMillis()).removeSuffix(" left")}" }
    val shape = RoundedCornerShape(16.dp)

    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (selected) NandiSelectedBg else NandiSurfaceElevated, shape)
            .border(BorderStroke(1.dp, if (selected) NandiAccent.copy(alpha = 0.35f) else NandiOutline), shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAvatar(name, 38)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name ?: "Profile", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            line?.let { Text(it, fontSize = 12.sp, color = NandiTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Icon(NandiIcons.ChevronRight, contentDescription = "Open profile", tint = NandiTextMuted, modifier = Modifier.size(20.dp))
    }
    Text(
        "© ${BrandConfig.COMPANY_NAME}", fontSize = 11.sp, color = NandiTextMuted,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp)
    )
}

@Composable
private fun NavRow(page: NavPage, selected: Boolean, badge: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val accent = NandiAccent
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).height(RowHeight).clip(shape)
            .then(
                if (selected) Modifier.background(NandiSelectedBg, shape)
                    .border(BorderStroke(1.dp, accent.copy(alpha = 0.35f)), shape)
                else Modifier
            )
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            page.icon, contentDescription = null, modifier = Modifier.size(20.dp),
            tint = if (selected) accent else NandiTextMuted
        )
        Spacer(Modifier.size(14.dp))
        Text(
            page.label,
            color = if (selected) accent else NandiTextSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        // A dot says this page has something waiting, like a newer version.
        if (badge) Spacer(Modifier.size(8.dp).background(accent, CircleShape))
    }
}

@Composable
private fun DrawerHeader(assistantName: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.nandi_emblem), contentDescription = BrandConfig.COMPANY_NAME, modifier = Modifier.size(44.dp))
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                assistantName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(BrandConfig.COMPANY_NAME, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Slim bar above every page: the menu button and the page title. */
@Composable
fun AppTopBar(
    title: String,
    onMenuClick: () -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        // The status bar is hidden, so keep the same breathing room at the top that it used to take.
        modifier.padding(top = 44.dp).fillMaxWidth().height(AppTopBarHeight).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shape = RoundedCornerShape(13.dp)
        Box(
            Modifier.size(40.dp).clip(shape).background(NandiSurfaceElevated)
                .border(BorderStroke(1.dp, NandiOutline), shape)
                .clickable(onClick = onMenuClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(NandiIcons.Menu, contentDescription = "Open menu", modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.size(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // Day and night switch.
        IconButton(onClick = onToggleTheme) {
            Icon(
                if (isDarkTheme) NandiIcons.LightMode else NandiIcons.DarkMode,
                contentDescription = if (isDarkTheme) "Switch to day theme" else "Switch to night theme"
            )
        }
    }
}
