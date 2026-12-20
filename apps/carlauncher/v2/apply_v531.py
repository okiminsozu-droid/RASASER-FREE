#!/usr/bin/env python3
"""Add V531 cockpit wiring after the unchanged V530 engine patch.
The original archive and apply_v2.py remain byte-for-byte unchanged.
"""
from pathlib import Path

root=Path(__file__).resolve().parent.parent / "original"
main=root / "app/src/main/java/com/rasaser/launcher/MainActivity.kt"
s=main.read_text(encoding="utf-8")
def patch(before,after,expected=1):
    global s
    n=s.count(before)
    if n!=expected:
        raise SystemExit(f"V531 anchor expected {expected}, found {n}: {before[:100]}")
    s=s.replace(before,after)

patch('    var tvOpen by remember { mutableStateOf(false) }','''    var tvOpen by remember { mutableStateOf(false) }
    var cockpitTvActive by remember { mutableStateOf(false) }
    var cockpitTvState by remember { mutableStateOf(TvHomeState()) }
    var cockpitTvRequest by remember { mutableStateOf<TvHomeRequest?>(null) }
    var cockpitTvRevision by remember { mutableIntStateOf(0) }''')

patch('    fun nextStation(step: Int) {','''    fun toggleRadioFavorite(station:RadioStation) {
        radioFavorites=if(station.url in radioFavorites)radioFavorites-station.url else radioFavorites+station.url
        favoriteRadios=if(station.url in radioFavorites)(favoriteRadios+station).distinctBy{it.url} else favoriteRadios.filterNot{it.url==station.url}
        saveRadioFavorites(act.applicationContext,favoriteRadios)
        prefs.edit().putStringSet("radio_favorites",radioFavorites).apply()
    }
    fun nextStation(step: Int) {''')
old='''radioFavorites=if(station.url in radioFavorites) radioFavorites-station.url else radioFavorites+station.url
                                favoriteRadios=if(station.url in radioFavorites) (favoriteRadios+station).distinctBy { it.url } else favoriteRadios.filterNot { it.url == station.url }
                                saveRadioFavorites(act.applicationContext,favoriteRadios)
                                prefs.edit().putStringSet("radio_favorites",radioFavorites).apply()'''
patch(old,'toggleRadioFavorite(station)')
patch('    val tvControl=remember { arrayOf<(String)->Boolean>({false}) }','''    val tvControl=remember { arrayOf<(String)->Boolean>({false}) }
    fun cockpitTvAction(action:String) {
        tvVoiceQuery=""
        cockpitTvActive=true
        cockpitTvRevision++
        cockpitTvRequest=TvHomeRequest(cockpitTvRevision,action)
    }
    fun closeCockpitTv() {
        tvOpen=false
        cockpitTvActive=false
        cockpitTvRequest=null
        cockpitTvState=TvHomeState()
    }''')
# Preserve media voice commands while TV is playing from its home tile.
patch('tvOpen && tvControl[0](', '(tvOpen || cockpitTvActive) && tvControl[0](', expected=3)
patch('"tv" -> { tvVoiceQuery=cmd.arg; tvVoiceRevision++; tvOpen=true }',
      '"tv" -> { tvVoiceQuery=cmd.arg; tvVoiceRevision++; cockpitTvActive=true; tvOpen=true }')
patch('"tvStop" -> { tvOpen=false }','"tvStop" -> closeCockpitTv()')
patch('''musicTitle=t("music"),radioTitle=t("radio"),station=radioStatus.ifBlank{stations.getOrNull(stationIndex)?.title ?: t("noStations")},
                tvTitle=t("tv"),homeTitle=t("home"),appsTitle=t("apps"),vehicleTitle=PremiumUiRules.label(lang,"vehicle")''','''musicTitle=t("music"),radioTitle=t("radio"),station=stations.getOrNull(stationIndex)?.title ?: t("noStations"),
                tvTitle=t("tv"),homeTitle=t("home"),appsTitle=t("apps"),vehicleTitle=PremiumUiRules.label(lang,"vehicle"),
                clock=clock.format(now),weatherValue=proWeather?.let{ "${it.temperature.roundToInt()}°C"+if(it.cached)" · "+CockpitWords.text(lang,"cached") else "" } ?: "—",
                radioActive=radioWanted,radioFavorite=stations.getOrNull(stationIndex)?.url?.let{it in radioFavorites}==true,
                radioReady=stations.getOrNull(stationIndex)!=null,radioStatus=radioStatus,tvHome=cockpitTvState''')
patch('''                    "radio" -> openRadioDirectory()
                    "tv" -> {tvVoiceQuery="";tvOpen=true}''','''                    "radio" -> openRadioDirectory()
                    "radioPrevious" -> if(stations.isNotEmpty())nextStation(-1) else openRadioDirectory()
                    "radioNext" -> if(stations.isNotEmpty())nextStation(1) else openRadioDirectory()
                    "radioToggle" -> if(stations.isNotEmpty())togglePlay() else openRadioDirectory()
                    "radioFavorite" -> stations.getOrNull(stationIndex)?.let{toggleRadioFavorite(it)}
                    "tv" -> {tvVoiceQuery="";cockpitTvRequest=null;cockpitTvActive=true;tvOpen=true}
                    "tvPrevious" -> cockpitTvAction("previous")
                    "tvNext" -> cockpitTvAction("next")
                    "tvToggle" -> cockpitTvAction("toggle")
                    "tvFavorite" -> cockpitTvAction("favorite")''')
patch('''    if (tvOpen) TelevisionWindow(''','''    if (tvOpen || cockpitTvActive) TelevisionWindow(''')
patch('''worldDirectoryRevision, tvVoiceQuery, tvVoiceRevision, tvControl
    ) { tvOpen = false }''','''worldDirectoryRevision, tvVoiceQuery, tvVoiceRevision, tvControl,
        visible=tvOpen,homeRequest=cockpitTvRequest,onHomeState={cockpitTvState=it},
        onMinimize={tvOpen=false;cockpitTvActive=true}
    ) { closeCockpitTv() }''')
main.write_text(s,encoding="utf-8")
print("V531 cockpit integration verified and applied.")

gradle=root / "app/build.gradle.kts"
g=gradle.read_text(encoding="utf-8")
if g.count('versionCode = 54') != 1 or g.count('versionName = "1.5.30-premium-test"') != 1:
    raise SystemExit("Unexpected V530 build version")
gradle.write_text(g.replace('versionCode = 54','versionCode = 55').replace('versionName = "1.5.30-premium-test"','versionName = "1.5.31-premium-test"'),encoding="utf-8")
