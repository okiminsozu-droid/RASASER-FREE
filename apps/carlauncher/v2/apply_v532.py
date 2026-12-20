#!/usr/bin/env python3
"""Apply the isolated V532 configurable dock to the approved V531 build."""
from pathlib import Path
from shutil import copy2

here = Path(__file__).resolve().parent
root = here.parent / "original"
java = root / "app/src/main/java/com/rasaser/launcher"
main = java / "MainActivity.kt"
s = main.read_text(encoding="utf-8")

def patch(old, new):
    global s
    if s.count(old) != 1:
        raise SystemExit(f"V532 anchor mismatch ({s.count(old)}): {old[:100]}")
    s = s.replace(old, new, 1)

patch('    var shortcutOptions by remember { mutableStateOf<String?>(null) }', '''    var shortcutOptions by remember { mutableStateOf<String?>(null) }
    var dockPkgs by remember { mutableStateOf(DockShortcutRules.decode(prefs.getString("premium_dock_packages_v532",null))) }
    var dockApps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var dockPickerOpen by remember { mutableStateOf(false) }
    var dockRemove by remember { mutableStateOf<AppItem?>(null) }
    fun persistDock(list:List<String>) {
        dockPkgs=DockShortcutRules.normalize(list)
        prefs.edit().putString("premium_dock_packages_v532",DockShortcutRules.encode(dockPkgs)).apply()
    }
    LaunchedEffect(dockPkgs,gpsForeground) {
        val requested=dockPkgs
        val icons=withContext(Dispatchers.IO) {
            requested.mapNotNull { pkg ->
                runCatching {
                    val pm=act.packageManager
                    val launch=pm.getLaunchIntentForPackage(pkg) ?: return@runCatching null
                    val info=pm.getApplicationInfo(pkg,0)
                    val activity=launch.resolveActivityInfo(pm,0)
                    AppItem(
                        (activity?.loadLabel(pm) ?: pm.getApplicationLabel(info)).toString(),
                        pkg,(activity?.loadIcon(pm) ?: pm.getApplicationIcon(pkg)).toBitmap(96,96).asImageBitmap()
                    )
                }.getOrNull()
            }
        }
        if(requested==dockPkgs) dockApps=icons
    }
    LaunchedEffect(motionActive) {
        if(motionActive) { dockPickerOpen=false; dockRemove=null }
    }''')
patch('radioReady=stations.getOrNull(stationIndex)!=null,radioStatus=radioStatus,tvHome=cockpitTvState',
      'radioReady=stations.getOrNull(stationIndex)!=null,radioStatus=radioStatus,tvHome=cockpitTvState,dockApps=dockApps')
patch('''                    "phone" -> act.tryStart(Intent(Intent.ACTION_DIAL))
                    "bluetooth" -> act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))''','''                    "phone" -> act.tryStart(Intent(Intent.ACTION_DIAL))
                    "dockAdd" -> if(!motionActive) dockPickerOpen=true else act.toast(ProjectionReceivers.text(lang,"park"))
                    "bluetooth" -> act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))''')
start=s.index('            PremiumCockpit(CockpitState(')
end=s.index('                    else -> Unit',start)
s=s[:end]+'''                    else -> when {
                        action.startsWith("dockLaunch:") -> {
                            val pkg=action.removePrefix("dockLaunch:")
                            if(pkg in dockPkgs) {
                                if(motionActive) act.toast(ProjectionReceivers.text(lang,"park"))
                                else {
                                    val intent=runCatching { act.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull()
                                    if(intent!=null) act.tryStart(intent) else act.toast(t("notfound"))
                                }
                            }
                        }
                        action.startsWith("dockRemove:") -> {
                            if(!motionActive) dockRemove=dockApps.firstOrNull{it.pkg==action.removePrefix("dockRemove:")}
                            else act.toast(ProjectionReceivers.text(lang,"park"))
                        }
                        else -> Unit
                    }'''+s[end+len('                    else -> Unit'):]
patch('''                                    "connections" -> {
                                        Text(PremiumUiRules.label(lang,"standalone"),color=Color.White)''','''                                    "connections" -> {
                                        Text(PremiumUiRules.label(lang,"standalone"),color=Color.White)
                                        TextButton(onClick={projectionInfo="";openProjection("Apple CarPlay")}){Text("Apple CarPlay")}
                                        TextButton(onClick={projectionInfo="";openProjection("Android Auto")}){Text("Android Auto")}
                                        TextButton(onClick={projectionInfo="vehicle"}){Text(PremiumUiRules.label(lang,"vehicle"))}''')
patch('    if (showApps) AppsDialog(', '''    if(dockPickerOpen && !motionActive) AppsDialog(
        act,accent,{dockPickerOpen=false},lang,
        onSelect={item->
            if(item.pkg!=act.packageName && item.pkg !in dockPkgs) {
                persistDock(DockShortcutRules.add(dockPkgs,item.pkg))
                if(item.pkg in dockPkgs) dockApps=(dockApps+item).distinctBy{it.pkg}
            }
            dockPickerOpen=false
        },dockOnly=true,excludedPackages=dockPkgs.toSet()
    )
    dockRemove?.let { item ->
        if(!motionActive) AlertDialog(
            onDismissRequest={dockRemove=null},
            title={Text(item.label)},
            confirmButton={TextButton(onClick={
                persistDock(DockShortcutRules.remove(dockPkgs,item.pkg))
                dockApps=dockApps.filterNot{it.pkg==item.pkg}
                dockRemove=null
            }){Text(t("remove"))}},
            dismissButton={TextButton(onClick={dockRemove=null}){Text(t("cancel"))}}
        )
    }
    if (showApps) AppsDialog(''')
patch('    lang: String = "tr", onSelect: ((AppItem) -> Unit)? = null', '''    lang: String = "tr", onSelect: ((AppItem) -> Unit)? = null,
    dockOnly:Boolean=false, excludedPackages:Set<String> = emptySet()''')
patch('''    val apps = remember {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(i, 0).map {
            AppItem(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm).toBitmap(96, 96).asImageBitmap())
        }.sortedBy { it.label.lowercase() }
    }''', '''    val apps = remember(dockOnly,excludedPackages) {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidates=pm.queryIntentActivities(i, 0)
        if(dockOnly) {
            candidates.filter{it.activityInfo.packageName!=ctx.packageName && it.activityInfo.packageName !in excludedPackages}
                .distinctBy{it.activityInfo.packageName}
                .mapNotNull { activity ->
                    runCatching {
                        AppItem(activity.loadLabel(pm).toString(), activity.activityInfo.packageName,
                            activity.loadIcon(pm).toBitmap(96,96).asImageBitmap())
                    }.getOrNull()
                }.sortedBy{it.label.lowercase()}
        } else {
            candidates.map {
                AppItem(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm).toBitmap(96, 96).asImageBitmap())
            }.sortedBy { it.label.lowercase() }
        }
    }''')
patch('''            LazyVerticalGrid(GridCells.Adaptive(96.dp), contentPadding = PaddingValues(16.dp)) {
                items(apps) { a ->''','''            LazyVerticalGrid(GridCells.Adaptive(96.dp), contentPadding = PaddingValues(16.dp)) {
                if(dockOnly && apps.isEmpty()) item { Text(uiText(lang,"notfound"),color=Color.White) }
                items(apps) { a ->''')
patch('onLongPress = { longPressed = a }','onLongPress = { if(dockOnly) onSelect?.invoke(a) else longPressed = a }')

gradle=root / "app/build.gradle.kts"
g=gradle.read_text(encoding="utf-8")
if g.count('versionCode = 55') != 1 or g.count('versionName = "1.5.31-premium-test"') != 1:
    raise SystemExit("Unexpected V531 build version")
main.write_text(s,encoding="utf-8")
copy2(here/"DockShortcutRules.kt",java/"DockShortcutRules.kt")
gradle.write_text(g.replace('versionCode = 55','versionCode = 56').replace('versionName = "1.5.31-premium-test"','versionName = "1.5.32-premium-test"'),encoding="utf-8")
print("V532 configurable dock integrated; V531 engines retained.")
