@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amine.nialauncher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsPage(val id: String, val emoji: String, val title: String, val sub: String)
val SETTINGS_PAGES = listOf(
    SettingsPage("poster", "🖼", "Style Affiche", "Thèmes comme sur TikTok, titre, horloge, polices, couleurs, photo"),
    SettingsPage("lock", "🔒", "Écran de verrouillage", "Activer, horloge, batterie, message"),
    SettingsPage("look", "🎨", "Couleurs & fonds d'écran", "Thèmes complets, couleurs, police, fonds d'écran"),
    SettingsPage("home_screen", "🏠", "Écran d'accueil", "Mode liste ou affiche, widgets, icônes"),
    SettingsPage("infos", "🔔", "Notifications & infos", "Notifications, musique, météo, agenda"),
    SettingsPage("gestures", "✋", "Gestes", "Double-tap, glisser, barre d'état"),
    SettingsPage("search", "🔍", "Recherche", "Contacts, calculatrice, web"),
    SettingsPage("wellbeing", "🧘", "Bien-être", "Mode concentration, limite de temps"),
    SettingsPage("system", "⚙", "Système & sauvegarde", "Launcher par défaut, sauvegarde, version"),
    SettingsPage("wizard", "🚀", "Assistant de configuration", "Tout régler en 2 minutes, étape par étape"),
)

fun isDefaultLauncher(ctx: Context): Boolean = try {
    ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName == ctx.packageName
} catch (_: Throwable) { false }

@Composable
fun SettingsHome(th: NiaTheme, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); r++ } }
    val todo = remember(r) {
        buildList {
            if (!isDefaultLauncher(ctx)) add("Nia n'est pas encore ton écran d'accueil")
            if (!p.getBoolean("lockscreen", false)) add("Écran de verrouillage Nia désactivé")
            if (!NotifService.enabled(ctx)) add("Notifications & musique non autorisées")
            if ((p.getString("w_city", "") ?: "").isBlank()) add("Ville météo non définie")
        }
    }
    // status card
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).clip(RoundedCornerShape(20.dp))
        .background(if (todo.isEmpty()) Color(0x2600C853) else Color(0x26FFC107)).clickable { onOpen("wizard") }.padding(16.dp)) {
        Column {
            Text(if (todo.isEmpty()) "✅ Tout est configuré" else "⚡ ${todo.size} chose(s) à régler",
                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            todo.forEach { Text("• $it", color = Color(0xFFDDDDDD), fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp)) }
            if (todo.isNotEmpty()) Surface(onClick = { onOpen("wizard") }, shape = RoundedCornerShape(50), color = th.accent, modifier = Modifier.padding(top = 12.dp)) {
                Text("Régler maintenant →", color = Color.Black, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
    }
    SETTINGS_PAGES.filter { it.id != "wizard" }.forEach { pg ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x1AFFFFFF))
            .clickable { onOpen(pg.id) }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(th.accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) { Text(pg.emoji, fontSize = 22.sp) }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(pg.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(pg.sub, color = Color(0xFF9E9E9E), fontSize = 12.sp, maxLines = 2)
            }
            Text("›", color = Color(0xFF9E9E9E), fontSize = 26.sp)
        }
    }
    Text("Astuce : appui long sur l'écran d'accueil ou sur l'horloge = ouvrir ces réglages.", color = Color(0xFF777777), fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
}

@Composable
fun HomeModeSwitch(th: NiaTheme) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    var mode by remember { mutableIntStateOf(p.getInt("layout", 0)) }
    Section("STYLE DE L'ÉCRAN D'ACCUEIL", th)
    Row {
        listOf(Triple(0, "📋", "Liste\n(style Niagara)"), Triple(1, "🖼", "Affiche\n(style TikTok)")).forEach { (i, e, t) ->
            Column(Modifier.weight(1f).padding(end = if (i == 0) 8.dp else 0.dp).clip(RoundedCornerShape(18.dp))
                .background(if (mode == i) th.accent.copy(alpha = .25f) else Color(0x1AFFFFFF))
                .border(if (mode == i) 2.dp else 0.dp, th.accent, RoundedCornerShape(18.dp))
                .clickable { mode = i; p.edit().putInt("layout", i).apply(); NiaState.bump() }.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(e, fontSize = 30.sp); Text(t, color = Color.White, textAlign = TextAlign.Center, fontSize = 14.sp)
            }
        }
    }
}

/* ---------------- First-run / setup wizard ---------------- */
@Composable
fun SetupWizard(th: NiaTheme, act: MainActivity, onTheme: (Int) -> Unit, onClock: (Int) -> Unit, onFont: (Int) -> Unit, onGo: (String) -> Unit, onFinish: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val total = 5
    @Composable fun Big(text: String, onClick: () -> Unit) = Surface(onClick = onClick, shape = RoundedCornerShape(50), color = th.accent, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text(text, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(14.dp))
    }
    @Composable fun Skip(text: String = "Passer", onClick: () -> Unit) = TextButton(onClick, Modifier.fillMaxWidth()) { Text(text, color = Color(0xFFAAAAAA)) }

    // progress
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        repeat(total) { i -> Box(Modifier.weight(1f).padding(horizontal = 3.dp).height(5.dp).clip(CircleShape).background(if (i <= step) th.accent else Color(0x33FFFFFF))) }
    }
    Text("Étape ${step + 1} sur $total", color = Color(0xFF9E9E9E), fontSize = 12.sp)

    when (step) {
        0 -> {
            Text("Quel style veux-tu ? 👋", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
            Text("Tu pourras changer plus tard.", color = Color(0xFFBBBBBB))
            Row(Modifier.padding(top = 16.dp)) {
                listOf(Triple(1, "🖼", "Affiche\nGrand titre, horloge, fond photo (comme TikTok)"), Triple(0, "📋", "Liste\nToutes tes apps de A à Z (comme Niagara)")).forEach { (i, e, t) ->
                    Column(Modifier.weight(1f).padding(end = if (i == 1) 8.dp else 0.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x1AFFFFFF))
                        .clickable { p.edit().putInt("layout", i).apply(); NiaState.bump(); step = 1 }.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(e, fontSize = 40.sp); Text(t, color = Color.White, textAlign = TextAlign.Center, fontSize = 13.sp)
                    }
                }
            }
        }
        1 -> {
            val poster = p.getInt("layout", 0) == 1
            Text("Choisis un thème 🎨", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
            Text("Touche un thème : il s'applique tout de suite. Tu pourras tout personnaliser ensuite.", color = Color(0xFFBBBBBB))
            FlowRow(Modifier.padding(top = 12.dp)) {
                if (poster) POSTER_PRESETS.forEach { pr ->
                    val img by produceState<ImageBitmap?>(null, pr.bg) { value = withContext(Dispatchers.Default) { posterBitmap(ctx, pr.bg)?.asImageBitmap() } }
                    val sel = p.getString("pz_bg", "") == pr.bg && r >= 0
                    Column(Modifier.padding(end = 10.dp, bottom = 10.dp).clickable { applyPreset(p, pr); p.edit().putBoolean("pz_lock", true).apply(); NiaState.bump(); r++ },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(84.dp, 150.dp).clip(RoundedCornerShape(14.dp)).background(Color.DarkGray).border(if (sel) 3.dp else 0.dp, th.accent, RoundedCornerShape(14.dp))) {
                            img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            Text("12:34", fontFamily = pFont(pr.mFont), fontWeight = FontWeight.Black, color = Color(pr.mColor), fontSize = 18.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp))
                        }
                        Text(pr.name, color = Color.White, fontSize = 11.sp)
                    }
                } else PRESETS.forEach { pr ->
                    val w = WALLS[pr.wall]; val cols = w.colors.map { Color(it) }
                    Column(Modifier.padding(end = 10.dp, bottom = 10.dp).clickable {
                        onTheme(pr.theme); onClock(pr.clock); onFont(pr.font); NiaState.bump()
                        scope.launch(Dispatchers.IO) { try { android.app.WallpaperManager.getInstance(ctx).setBitmap(makeWall(ctx, w), null, true, 3) } catch (_: Throwable) {} }
                        Toast.makeText(ctx, "${pr.name} ✔", Toast.LENGTH_SHORT).show()
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(84.dp, 140.dp).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(cols)))
                        Text(pr.name, color = Color.White, fontSize = 11.sp)
                    }
                }
            }
            Big("Suivant →") { step = 2 }
        }
        2 -> {
            Text("Ta ville 🌤", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
            Text("Pour afficher la météo sur l'accueil et l'écran verrouillé.", color = Color(0xFFBBBBBB))
            var city by remember { mutableStateOf(p.getString("w_city", "") ?: "") }
            var busy by remember { mutableStateOf(false) }
            TextField(city, { city = it }, singleLine = true, placeholder = { Text("ex. Hammamet") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Big("Valider →") {
                if (city.isBlank()) { step = 3; return@Big }
                busy = true
                scope.launch {
                    val g = withContext(Dispatchers.IO) { Weather.geocode(city.trim()) }
                    busy = false
                    if (g == null) Toast.makeText(ctx, "Ville introuvable, vérifie l'orthographe ou la connexion", Toast.LENGTH_SHORT).show()
                    else { p.edit().putFloat("w_lat", g.first.toFloat()).putFloat("w_lon", g.second.toFloat()).putString("w_city", g.third).putBoolean("weather_on", true).apply(); NiaState.bump(); step = 3 }
                }
            }
            Skip { step = 3 }
        }
        3 -> {
            val def = remember(r) { isDefaultLauncher(ctx) }
            val notif = remember(r) { NotifService.enabled(ctx) }
            Text("Autorisations 🔑", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
            Text("Touche chaque ligne, accepte, puis reviens ici avec le bouton Retour.", color = Color(0xFFBBBBBB))
            @Composable fun Line(ok: Boolean, t: String, sub: String, onClick: () -> Unit) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x1AFFFFFF)).clickable { onClick() }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ok) "✅" else "👉", fontSize = 22.sp)
                    Column(Modifier.padding(start = 12.dp)) { Text(t, color = Color.White, fontWeight = FontWeight.SemiBold); Text(sub, color = Color(0xFF9E9E9E), fontSize = 12.sp) }
                }
            }
            Line(def, "Nia comme écran d'accueil", "Choisis « Nia Launcher » dans la liste") { safeStart(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
            Line(notif, "Notifications & musique", "Active « Nia Launcher – Notifications »") { safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            Big("Suivant →") { step = 4 }
        }
        else -> {
            Text("Écran de verrouillage 🔒", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
            Text("Pour voir ton thème quand tu allumes l'écran. Fais les lignes ❌ dans l'ordre.", color = Color(0xFFBBBBBB))
            LockSetup(th, act)
            Big("Terminer ✔") { onFinish() }
        }
    }
    if (step > 0) TextButton({ step-- }) { Text("← Étape précédente", color = Color(0xFFAAAAAA)) }
}

/* ---------------- App long-press sheet ---------------- */
@Composable
fun SheetAction(emoji: String, label: String, onClick: () -> Unit) {
    Column(Modifier.width(72.dp).clip(RoundedCornerShape(16.dp)).clickable { onClick() }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 22.sp) }
        Text(label, color = Color.White, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun SheetItem(emoji: String, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 12.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 18.sp, modifier = Modifier.width(32.dp)); Text(label, color = Color.White, fontSize = 15.sp)
    }
}
