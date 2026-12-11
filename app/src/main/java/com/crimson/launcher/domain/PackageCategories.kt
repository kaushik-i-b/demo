package com.crimson.launcher.domain

/**
 * Bundled package → category database. Curated, offline, deterministic.
 * Exact package names first; prefixes catch families (e.g. all "com.google.android.apps.photos*").
 */
object PackageCategories {
    private val C = AppCategory.COMMUNICATION
    private val S = AppCategory.SOCIAL
    private val F = AppCategory.FINANCE
    private val SH = AppCategory.SHOPPING
    private val P = AppCategory.PRODUCTIVITY
    private val A = AppCategory.AI
    private val D = AppCategory.DEVELOPMENT
    private val E = AppCategory.ENTERTAINMENT
    private val PH = AppCategory.PHOTOGRAPHY
    private val T = AppCategory.TRAVEL
    private val H = AppCategory.HEALTH
    private val U = AppCategory.UTILITIES
    private val G = AppCategory.GAMES
    private val SY = AppCategory.SYSTEM

    val exact: Map<String, AppCategory> = mapOf(
        // Communication
        "com.whatsapp" to C, "com.whatsapp.w4b" to C, "org.telegram.messenger" to C, "org.thoughtcrime.securesms" to C,
        "com.google.android.apps.messaging" to C, "com.android.mms" to C, "com.samsung.android.messaging" to C,
        "com.google.android.dialer" to C, "com.android.dialer" to C, "com.nothing.dialer" to C, "com.android.contacts" to C,
        "com.google.android.contacts" to C, "com.google.android.gm" to C, "com.microsoft.office.outlook" to C,
        "com.google.android.apps.tachyon" to C, "com.skype.raider" to C, "com.viber.voip" to C, "jp.naver.line.android" to C,
        "com.discord" to C, "com.facebook.orca" to C, "com.google.android.apps.dynamite" to C, "ch.protonmail.android" to C,
        "com.truecaller" to C, "com.google.android.apps.googlevoice" to C, "us.zoom.videomeetings" to C, "com.google.android.apps.meetings" to C,
        // Social
        "com.instagram.android" to S, "com.facebook.katana" to S, "com.facebook.lite" to S, "com.twitter.android" to S,
        "com.zhiliaoapp.musically" to S, "com.snapchat.android" to S, "com.linkedin.android" to S, "com.reddit.frontpage" to S,
        "com.pinterest" to S, "com.instagram.barcelona" to S, "com.bsky.app" to S, "org.joinmastodon.android" to S,
        "com.sharechat.app" to S, "in.mohalla.sharechat" to S, "com.tumblr" to S, "com.quora.android" to S, "com.threads.android" to S,
        // Finance (India-heavy plus global)
        "com.google.android.apps.nbu.paisa.user" to F, "net.one97.paytm" to F, "com.phonepe.app" to F, "in.org.npci.upiapp" to F,
        "com.sbi.lotusintouch" to F, "com.sbi.upi" to F, "com.snapwork.hdfc" to F, "com.hdfcbank.payzapp" to F, "com.csam.icici.bank.imobile" to F,
        "com.axis.mobile" to F, "com.msf.kbank.mobile" to F, "com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge" to F,
        "com.zerodha.kite3" to F, "com.zerodha.coin" to F, "com.nextbillion.groww" to F, "in.upstox.pro" to F, "com.dreamplug.androidapp" to F,
        "com.mobikwik_new" to F, "com.amazon.mShop.android.shopping.pay" to F, "com.paypal.android.p2pmobile" to F, "com.revolut.revolut" to F,
        "com.transferwise.android" to F, "com.chase.sig.android" to F, "com.americanexpress.android.acctsvcs.us" to F, "com.citi.citimobile" to F,
        "com.emiratesnbd.android" to F, "com.enbd.liv" to F, "com.slice" to F, "com.jupiter.money" to F, "com.epifi.paisa" to F, "com.bajajfinserv.dfin" to F,
        "com.coinbase.android" to F, "com.binance.dev" to F, "com.google.android.apps.walletnfcrel" to F, "com.samsung.android.spay" to F,
        // Shopping & food delivery
        "com.amazon.mShop.android.shopping" to SH, "in.amazon.mShop.android.shopping" to SH, "com.flipkart.android" to SH, "com.myntra.android" to SH,
        "com.meesho.supply" to SH, "com.application.zomato" to SH, "in.swiggy.android" to SH, "com.grofers.customerapp" to SH, "com.zeptoconsumerapp" to SH,
        "com.bigbasket.mobileapp" to SH, "com.ebay.mobile" to SH, "com.alibaba.aliexpresshd" to SH, "com.einnovation.temu" to SH, "com.shein.android" to SH,
        "com.ubercab.eats" to SH, "com.dd.doordash" to SH, "com.nykaa.app" to SH, "com.ajio.android" to SH, "com.jio.jiomart" to SH, "com.ikea.kompis" to SH,
        // Productivity
        "com.google.android.apps.docs" to P, "com.google.android.apps.docs.editors.docs" to P, "com.google.android.apps.docs.editors.sheets" to P,
        "com.google.android.apps.docs.editors.slides" to P, "com.google.android.keep" to P, "com.google.android.calendar" to P, "com.google.android.apps.tasks" to P,
        "com.microsoft.office.officehubrow" to P, "com.microsoft.office.word" to P, "com.microsoft.office.excel" to P, "com.microsoft.teams" to P,
        "com.microsoft.todos" to P, "com.microsoft.office.onenote" to P, "notion.id" to P, "com.Slack" to P, "com.todoist" to P, "com.evernote" to P,
        "com.dropbox.android" to P, "com.trello" to P, "com.asana.app" to P, "com.atlassian.android.jira.core" to P, "com.nothing.notes" to P,
        "com.adobe.reader" to P, "com.samsung.android.calendar" to P, "com.android.calendar" to P, "md.obsidian" to P,
        // AI
        "com.openai.chatgpt" to A, "com.anthropic.claude" to A, "com.google.android.apps.bard" to A, "ai.perplexity.app.android" to A,
        "com.microsoft.copilot" to A, "com.deepseek.chat" to A, "ai.x.grok" to A, "com.mistral.chat" to A, "com.character.ai" to A,
        "com.google.android.apps.labs.language.tailwind" to A,
        // Development
        "com.github.android" to D, "com.termux" to D, "com.gitlab.android" to D, "io.github.muntashirakon.AppManager" to D,
        "com.android.chrome.devtools" to D, "com.foxdebug.acode" to D, "com.jetbrains.space" to D, "com.vercel.vercel" to D, "com.server.auditor.ssh.client" to D,
        // Entertainment (video, music, reading, news)
        "com.google.android.youtube" to E, "com.google.android.apps.youtube.music" to E, "com.spotify.music" to E, "com.netflix.mediaclient" to E,
        "in.startv.hotstar" to E, "com.jio.media.ondemand" to E, "com.amazon.avod.thirdpartyclient" to E, "com.amazon.mp3" to E,
        "com.gaana" to E, "com.jio.media.jiobeats" to E, "com.audible.application" to E, "com.google.android.apps.podcasts" to E,
        "tv.twitch.android.app" to E, "com.disney.disneyplus" to E, "com.sonyliv" to E, "com.graymatrix.did" to E, "com.mxtech.videoplayer.ad" to E,
        "org.videolan.vlc" to E, "com.google.android.apps.magazines" to E, "com.google.android.apps.books" to E, "com.amazon.kindle" to E,
        "com.inshorts.android" to E, "com.pocketfm.novel" to E, "com.wynk.music" to E,
        // Photography
        "com.google.android.apps.photos" to PH, "com.google.android.GoogleCamera" to PH, "com.android.camera2" to PH, "com.android.camera" to PH,
        "com.nothing.camera" to PH, "com.adobe.lrmobile" to PH, "com.adobe.psmobile" to PH, "com.niksoftware.snapseed" to PH, "com.vsco.cam" to PH,
        "com.picsart.studio" to PH, "com.canva.editor" to PH, "com.lemon.lvoverseas" to PH, "com.nothing.gallery" to PH, "com.android.gallery3d" to PH,
        // Travel & maps & rides
        "com.google.android.apps.maps" to T, "com.ubercab" to T, "com.olacabs.customer" to T, "in.rapido.passenger" to T, "com.makemytrip" to T,
        "com.goibibo" to T, "com.cleartrip.android" to T, "in.redbus.android" to T, "com.booking" to T, "com.airbnb.android" to T, "com.tripadvisor.tripadvisor" to T,
        "cris.org.in.prs.ima" to T, "com.ixigo.train.ixitrain" to T, "com.indigo.hiflyer" to T, "com.emirates.mobile" to T, "com.waze" to T,
        "com.google.android.apps.travel.onthego" to T, "net.mbc.shahid" to T,
        // Health & fitness
        "com.google.android.apps.fitness" to H, "com.google.android.apps.healthdata" to H, "com.strava" to H, "com.myfitnesspal.android" to H,
        "com.fitbit.FitbitMobile" to H, "com.healthifyme.basic" to H, "fit.cure.android" to H, "com.calm.android" to H, "com.getsomeheadspace.android" to H,
        "com.practo.fabric" to H, "com.nothing.x" to H, "com.samsung.android.app.health" to H, "com.flo.health" to H, "com.cultfit.android" to H,
        // Utilities
        "com.google.android.calculator" to U, "com.android.calculator2" to U, "com.nothing.calculator" to U, "com.google.android.deskclock" to U,
        "com.android.deskclock" to U, "com.google.android.apps.nbu.files" to U, "com.google.android.documentsui" to U, "com.android.documentsui" to U,
        "com.google.android.apps.translate" to U, "com.google.android.googlequicksearchbox" to U, "com.android.chrome" to U, "org.mozilla.firefox" to U,
        "com.brave.browser" to U, "com.microsoft.emmx" to U, "com.duckduckgo.mobile.android" to U, "com.google.android.apps.recorder" to U,
        "com.nothing.recorder" to U, "com.google.android.apps.authenticator2" to U, "com.x8bit.bitwarden" to U, "com.agilebits.onepassword" to U,
        "com.google.android.apps.weather" to U, "com.nothing.weather" to U, "com.google.ar.lens" to U, "com.google.android.apps.safetyhub" to U,
        "com.google.android.inputmethod.latin" to U, "com.swiftkey.swiftkeyapp" to U, "com.android.vending" to U,
        // System
        "com.android.settings" to SY, "com.google.android.apps.wellbeing" to SY, "com.google.android.gms" to SY, "com.android.stk" to SY,
        "com.nothing.thirdparty" to SY, "com.android.providers.downloads.ui" to SY, "com.google.android.apps.restore" to SY,
        "com.android.emergency" to SY, "com.google.android.apps.turbo" to SY, "com.android.traceur" to SY,
    )

    /** Ordered: longest/most specific first. */
    val prefixes: List<Pair<String, AppCategory>> = listOf(
        "com.google.android.apps.photos" to PH,
        "com.google.android.apps.youtube" to E,
        "com.google.android.apps.docs" to P,
        "com.microsoft.office" to P,
        "com.supercell." to G, "com.king." to G, "com.miniclip." to G, "com.rovio." to G, "com.ea.gp." to G, "com.ea.game." to G,
        "com.tencent.ig" to G, "com.pubg." to G, "com.activision." to G, "com.gameloft." to G, "com.innersloth." to G, "com.mojang." to G,
        "com.dts.freefire" to G, "com.nianticlabs." to G, "com.roblox." to G, "com.kiloo." to G, "com.outfit7." to G, "com.chess" to G,
        "com.nothing.launcher" to SY,
        "com.crimson.launcher" to SY,
    )

    /** Whole package segments that indicate banking/payments (never matched against labels). */
    val financeTokens: List<String> = listOf(
        "bank", "banking", "upi", "paytm", "phonepe", "hdfc", "icici", "sbi", "yono", "axisbank", "kotak", "idfc", "indusind",
        "federalbank", "rbl", "pnb", "canara", "bankofbaroda", "unionbank", "zerodha", "groww", "upstox", "angelone", "wallet", "fintech",
    )
}
