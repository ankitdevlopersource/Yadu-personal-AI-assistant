package com.ankityadav.yadu.automation

import com.ankityadav.yadu.core.AutomationActionType
import com.ankityadav.yadu.core.AutomationPlan
import com.ankityadav.yadu.core.AutomationStep
import java.util.Locale
import java.util.UUID

/**
 * Pure Kotlin NLU parser translating natural Hindi, English, and Hinglish voice commands
 * into safe, structured multi-step AutomationPlans (never arbitrary code/eval).
 */
object VoiceOperatorParser {

    fun isStopCommand(rawInput: String): Boolean {
        val lower = rawInput.trim().trimEnd('.', ',', '!', '?', '।').trim().lowercase(Locale.ENGLISH)
        return Regex(
            "^(?:please\\s+)?(?:stop(?:\\s+(?:automation|task|action|now))?|ruk\\s*jao|ruko|band\\s+karo(?:\\s+automation)?|cancel\\s+(?:automation|task))$"
        ).matches(lower) ||
            lower.contains("stop automation") ||
            lower.contains("automation band karo") ||
            lower.contains("automation roko")
    }

    fun isScreenOperatorCommand(rawInput: String): Boolean {
        return parseCommandToPlan(rawInput) != null
    }

    fun parseCommandToPlan(
        rawInput: String,
        knownGithubRepoUrl: String = ""
    ): AutomationPlan? {
        val trimmed = rawInput.trim().trimEnd('.', ',', '!', '?', '।').trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.ENGLISH)
        val isHindi = detectHindiOrHinglish(lower)

        // 1. Read current screen / inspect screen content
        if (Regex("\\b(what is on (?:my |the )?screen|read (?:the )?screen|screen\\s*(?:par|pe|mein)\\s*kya\\s*hai|screen\\s*padho|kya\\s*dikh\\s*raha\\s*hai|summarize\\s*(?:the\\s*)?screen)\\b")
                .containsMatchIn(lower)
        ) {
            return AutomationPlan(
                planId = nextId(),
                rawCommand = trimmed,
                normalizedIntent = "READ_SCREEN",
                summary = "Observe active screen elements and OCR text locally, then summarize.",
                language = if (isHindi) "hi" else "en",
                requiresAccessibility = true,
                isMultiStep = false,
                steps = listOf(
                    AutomationStep(
                        stepIndex = 0,
                        action = AutomationActionType.READ_SCREEN,
                        description = "Read visible UI elements and local OCR text on screen"
                    )
                )
            )
        }

        // 2. Check Instagram notifications multi-step workflow
        if (lower.contains("instagram") && (lower.contains("notification") || lower.contains("notifications") || lower.contains("activity"))) {
            return AutomationPlan(
                planId = nextId(),
                rawCommand = trimmed,
                normalizedIntent = "INSTAGRAM_NOTIFICATIONS",
                summary = "Open Instagram, navigate to Notifications, and summarize activity.",
                language = if (isHindi) "hi" else "en",
                requiresAccessibility = true,
                requiresAppLaunch = true,
                targetAppName = "Instagram",
                targetPackage = "com.instagram.android",
                steps = listOf(
                    AutomationStep(
                        stepIndex = 0,
                        action = AutomationActionType.OPEN_APP,
                        description = "Launch Instagram",
                        targetText = "instagram",
                        expectedPackage = "com.instagram.android"
                    ),
                    AutomationStep(
                        stepIndex = 1,
                        action = AutomationActionType.TAP_NODE,
                        description = "Open Notifications tab",
                        targetText = "Notifications",
                        targetViewId = "notification"
                    ),
                    AutomationStep(
                        stepIndex = 2,
                        action = AutomationActionType.READ_SCREEN,
                        description = "Read visible Instagram notifications"
                    )
                )
            )
        }

        // 3. WhatsApp full multi-step UI automation ("WhatsApp kholo aur Rahul ko Hello message bhejo")
        parseWhatsAppMultiStep(trimmed)?.let { (contact, message) ->
            return AutomationPlan(
                planId = nextId(),
                rawCommand = trimmed,
                normalizedIntent = "WHATSAPP_SEND_MESSAGE",
                summary = "Open WhatsApp, find '$contact', compose '$message', ask confirmation, then send & verify.",
                language = if (isHindi) "hi" else "en",
                requiresAccessibility = true,
                requiresAppLaunch = true,
                targetAppName = "WhatsApp",
                targetPackage = "com.whatsapp",
                steps = listOf(
                    AutomationStep(
                        stepIndex = 0,
                        action = AutomationActionType.OPEN_APP,
                        description = "Launch WhatsApp",
                        targetText = "whatsapp",
                        expectedPackage = "com.whatsapp"
                    ),
                    AutomationStep(
                        stepIndex = 1,
                        action = AutomationActionType.TAP_NODE,
                        description = "Tap WhatsApp Search bar",
                        targetText = "Search",
                        targetViewId = "search"
                    ),
                    AutomationStep(
                        stepIndex = 2,
                        action = AutomationActionType.TYPE_TEXT,
                        description = "Type contact name '$contact'",
                        targetText = "Search",
                        targetViewId = "search_src_text",
                        inputText = contact
                    ),
                    AutomationStep(
                        stepIndex = 3,
                        action = AutomationActionType.TAP_NODE,
                        description = "Select contact '$contact' (disambiguate if multiple)",
                        targetText = contact,
                        disambiguateMultipleMatches = true,
                        expectedTextOnScreen = contact
                    ),
                    AutomationStep(
                        stepIndex = 4,
                        action = AutomationActionType.TYPE_TEXT,
                        description = "Type message '$message'",
                        targetText = "Message",
                        targetViewId = "entry",
                        inputText = message,
                        expectedTextOnScreen = message
                    ),
                    AutomationStep(
                        stepIndex = 5,
                        action = AutomationActionType.ASK_CONFIRMATION,
                        description = "Confirm sending '$message' to $contact",
                        targetText = contact,
                        inputText = message,
                        isIrreversible = true,
                        requiresUserConfirmation = true
                    ),
                    AutomationStep(
                        stepIndex = 6,
                        action = AutomationActionType.TAP_NODE,
                        description = "Tap WhatsApp Send button and verify sent message",
                        targetText = "Send",
                        targetViewId = "send",
                        expectedTextOnScreen = message,
                        isIrreversible = true,
                        maxRetries = 1
                    )
                )
            )
        }

        // 4. YouTube open + search multi-step ("Yadu, YouTube open karo aur Python tutorial search karo")
        if (Regex("\\b(youtube|you\\s*tube|yt)\\b").containsMatchIn(lower) &&
            Regex("\\b(search|dhundo|khojo|find|look\\s*up|tutorial|video)\\b").containsMatchIn(lower)
        ) {
            val query = extractYouTubeQuery(trimmed)
            if (query.isNotBlank()) {
                return AutomationPlan(
                    planId = nextId(),
                    rawCommand = trimmed,
                    normalizedIntent = "YOUTUBE_SEARCH",
                    summary = "Open YouTube, tap Search, type '$query', submit, and verify results.",
                    language = if (isHindi) "hi" else "en",
                    requiresAccessibility = true,
                    requiresAppLaunch = true,
                    targetAppName = "YouTube",
                    targetPackage = "com.google.android.youtube",
                    steps = listOf(
                        AutomationStep(
                            stepIndex = 0,
                            action = AutomationActionType.OPEN_APP,
                            description = "Launch YouTube",
                            targetText = "youtube",
                            expectedPackage = "com.google.android.youtube"
                        ),
                        AutomationStep(
                            stepIndex = 1,
                            action = AutomationActionType.TAP_NODE,
                            description = "Tap YouTube Search icon",
                            targetText = "Search",
                            targetViewId = "menu_search"
                        ),
                        AutomationStep(
                            stepIndex = 2,
                            action = AutomationActionType.TYPE_TEXT,
                            description = "Enter search query '$query'",
                            targetText = "Search YouTube",
                            targetViewId = "search_edit_text",
                            inputText = query
                        ),
                        AutomationStep(
                            stepIndex = 3,
                            action = AutomationActionType.SUBMIT_SEARCH,
                            description = "Submit YouTube search and verify results",
                            targetViewId = "search_edit_text",
                            inputText = query,
                            expectedTextOnScreen = query
                        )
                    )
                )
            }
        }

        // 5. Chrome + GitHub repository or URL/search ("Chrome kholo aur meri GitHub repository open karo")
        if (Regex("\\b(chrome|browser)\\b").containsMatchIn(lower) &&
            (lower.contains("github") || lower.contains("repository") || lower.contains("repo") ||
                lower.contains("open") || lower.contains("kholo") || lower.contains("search") || lower.contains("check") ||
                lower.contains("http") || lower.contains(".com") || lower.contains(".org") || lower.contains(".io"))
        ) {
            val explicitUrl = Regex("(https?://[^\\s]+|(?:www\\.)?[a-z0-9-]+\\.[a-z]{2,}(?:/[^\\s]*)?)", RegexOption.IGNORE_CASE)
                .find(trimmed)?.value
            val isGithubRequest = lower.contains("github") || lower.contains("repository") || lower.contains("repo")
            val targetUrl = when {
                !explicitUrl.isNullOrBlank() -> if (explicitUrl.startsWith("http")) explicitUrl else "https://$explicitUrl"
                isGithubRequest && knownGithubRepoUrl.isNotBlank() -> knownGithubRepoUrl
                isGithubRequest -> "https://github.com/search?q=yadu+ai"
                else -> ""
            }
            if (targetUrl.isNotBlank()) {
                val expectedToken = if (isGithubRequest) "github" else targetUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
                return AutomationPlan(
                    planId = nextId(),
                    rawCommand = trimmed,
                    normalizedIntent = if (isGithubRequest) "CHROME_OPEN_GITHUB_REPO" else "CHROME_OPEN_URL",
                    summary = "Open Chrome, enter '$targetUrl', submit, and verify page loads.",
                    language = if (isHindi) "hi" else "en",
                    requiresAccessibility = true,
                    requiresAppLaunch = true,
                    targetAppName = "Chrome",
                    targetPackage = "com.android.chrome",
                    steps = listOf(
                        AutomationStep(
                            stepIndex = 0,
                            action = AutomationActionType.OPEN_APP,
                            description = "Launch Chrome",
                            targetText = "chrome",
                            expectedPackage = "com.android.chrome"
                        ),
                        AutomationStep(
                            stepIndex = 1,
                            action = AutomationActionType.TAP_NODE,
                            description = "Tap Chrome address bar",
                            targetText = "Search or type URL",
                            targetViewId = "url_bar"
                        ),
                        AutomationStep(
                            stepIndex = 2,
                            action = AutomationActionType.TYPE_TEXT,
                            description = "Enter '$targetUrl'",
                            targetText = "Search or type URL",
                            targetViewId = "url_bar",
                            inputText = targetUrl
                        ),
                        AutomationStep(
                            stepIndex = 3,
                            action = AutomationActionType.SUBMIT_SEARCH,
                            description = "Navigate to URL and verify page content",
                            targetViewId = "url_bar",
                            inputText = targetUrl,
                            expectedTextOnScreen = expectedToken
                        )
                    )
                )
            } else if (lower.contains("search")) {
                val query = extractChromeQuery(trimmed)
                if (query.isNotBlank()) {
                    return AutomationPlan(
                        planId = nextId(),
                        rawCommand = trimmed,
                        normalizedIntent = "CHROME_SEARCH",
                        summary = "Open Chrome, search '$query', and verify results.",
                        language = if (isHindi) "hi" else "en",
                        requiresAccessibility = true,
                        requiresAppLaunch = true,
                        targetAppName = "Chrome",
                        targetPackage = "com.android.chrome",
                        steps = listOf(
                            AutomationStep(0, AutomationActionType.OPEN_APP, "Launch Chrome", targetText = "chrome", expectedPackage = "com.android.chrome"),
                            AutomationStep(1, AutomationActionType.TAP_NODE, "Focus Chrome address bar", targetText = "Search or type URL", targetViewId = "url_bar"),
                            AutomationStep(2, AutomationActionType.TYPE_TEXT, "Type search query '$query'", targetText = "Search or type URL", targetViewId = "url_bar", inputText = query),
                            AutomationStep(3, AutomationActionType.SUBMIT_SEARCH, "Submit Chrome search", targetViewId = "url_bar", inputText = query, expectedTextOnScreen = query)
                        )
                    )
                }
            }
        }

        // 6. Settings -> Wi-Fi settings & toggle (respecting Android Q+ restrictions)
        if (Regex("\\b(wi-?fi|wifi)\\b").containsMatchIn(lower) &&
            Regex("\\b(settings|setting|on|off|enable|disable|toggle|kholo|open|karo|chalu|band)\\b").containsMatchIn(lower)
        ) {
            val wantsTurnOn = Regex("\\b(on|enable|chalu|start)\\b").containsMatchIn(lower)
            val wantsTurnOff = Regex("\\b(off|disable|band)\\b").containsMatchIn(lower)
            val desiredState = when {
                wantsTurnOn && !wantsTurnOff -> "on"
                wantsTurnOff && !wantsTurnOn -> "off"
                else -> ""
            }
            val steps = mutableListOf(
                AutomationStep(
                    stepIndex = 0,
                    action = AutomationActionType.OPEN_SETTINGS_PANEL,
                    description = "Open Android Wi-Fi Settings Panel",
                    targetText = "wifi",
                    expectedPackage = "com.android.settings"
                )
            )
            if (desiredState.isNotEmpty()) {
                steps.add(
                    AutomationStep(
                        stepIndex = 1,
                        action = AutomationActionType.TAP_NODE,
                        description = "Inspect and toggle Wi-Fi switch to $desiredState",
                        targetText = "Wi-Fi",
                        targetViewId = "switch_widget",
                        inputText = desiredState,
                        expectedTextOnScreen = "Wi-Fi"
                    )
                )
            }
            return AutomationPlan(
                planId = nextId(),
                rawCommand = trimmed,
                normalizedIntent = if (desiredState.isNotEmpty()) "SETTINGS_WIFI_TOGGLE" else "OPEN_WIFI_SETTINGS",
                summary = if (desiredState.isNotEmpty()) {
                    "Open Wi-Fi Settings, verify toggle state, and switch Wi-Fi $desiredState."
                } else {
                    "Open Android Wi-Fi Settings and verify."
                },
                language = if (isHindi) "hi" else "en",
                requiresAccessibility = desiredState.isNotEmpty(),
                requiresAppLaunch = true,
                targetAppName = "Wi-Fi Settings",
                targetPackage = "com.android.settings",
                steps = steps
            )
        }

        // 7. Navigation & Direct Gestures (scroll, swipe, back, home, tap, long press, double tap, type)
        if (Regex("\\b(scroll\\s+down|niche\\s+scroll|neeche\\s+scroll|scroll\\s+niche|swipe\\s+up|upar\\s+swipe)\\b").containsMatchIn(lower)) {
            return singleGesturePlan(trimmed, "SCROLL_DOWN", AutomationActionType.SCROLL_FORWARD, "Scroll down on current screen", isHindi)
        }
        if (Regex("\\b(scroll\\s+up|upar\\s+scroll|scroll\\s+upar|swipe\\s+down|niche\\s+swipe|neeche\\s+swipe)\\b").containsMatchIn(lower)) {
            return singleGesturePlan(trimmed, "SCROLL_UP", AutomationActionType.SCROLL_BACKWARD, "Scroll up on current screen", isHindi)
        }
        if (Regex("\\bswipe\\s+left\\b|baayein\\s+swipe").containsMatchIn(lower)) {
            return singleGesturePlan(trimmed, "SWIPE_LEFT", AutomationActionType.SWIPE_LEFT, "Swipe left across screen", isHindi)
        }
        if (Regex("\\bswipe\\s+right\\b|daayein\\s+swipe").containsMatchIn(lower)) {
            return singleGesturePlan(trimmed, "SWIPE_RIGHT", AutomationActionType.SWIPE_RIGHT, "Swipe right across screen", isHindi)
        }
        if (Regex("^(?:please\\s+)?(?:go\\s+back|back\\s+jao|wapas\\s+jao|piche\\s+jao|navigate\\s+back)$").matches(lower)) {
            return singleGesturePlan(trimmed, "GO_BACK", AutomationActionType.GO_BACK, "Perform Android Back navigation", isHindi)
        }
        if (Regex("^(?:please\\s+)?(?:go\\s+home|home\\s+screen\\s+jao|home\\s+jao)$").matches(lower)) {
            return singleGesturePlan(trimmed, "GO_HOME", AutomationActionType.GO_HOME, "Return to Android Home screen", isHindi)
        }

        // Long press target
        val longPressMatch = Regex("^(?:long\\s+press|hold)\\s+(?:on\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (longPressMatch != null) {
            val target = cleanTargetPhrase(longPressMatch.groupValues[1])
            if (target.isNotEmpty()) {
                return AutomationPlan(
                    planId = nextId(),
                    rawCommand = trimmed,
                    normalizedIntent = "LONG_PRESS_TARGET",
                    summary = "Find '$target' on screen and perform long press.",
                    language = if (isHindi) "hi" else "en",
                    requiresAccessibility = true,
                    isMultiStep = false,
                    steps = listOf(
                        AutomationStep(0, AutomationActionType.LONG_PRESS_NODE, "Long press '$target'", targetText = target)
                    )
                )
            }
        }

        // Tap / Click target ("tap Submit", "Settings par tap karo", "click Continue")
        val tapMatch = Regex("^(?:please\\s+)?(?:tap|click|press|select)\\s+(?:on\\s+)?(?:the\\s+)?(.+?)(?:\\s+button|\\s+option)?$", RegexOption.IGNORE_CASE).find(trimmed)
            ?: Regex("^(.+?)\\s+(?:par|pe)\\s+(?:tap|click)\\s+(?:karo|kardo|karein)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (tapMatch != null) {
            val target = cleanTargetPhrase(tapMatch.groupValues[1])
            if (target.isNotEmpty()) {
                return AutomationPlan(
                    planId = nextId(),
                    rawCommand = trimmed,
                    normalizedIntent = "TAP_ELEMENT",
                    summary = "Locate '$target' on screen and tap it.",
                    language = if (isHindi) "hi" else "en",
                    requiresAccessibility = true,
                    isMultiStep = false,
                    steps = listOf(
                        AutomationStep(
                            stepIndex = 0,
                            action = AutomationActionType.TAP_NODE,
                            description = "Tap '$target'",
                            targetText = target,
                            isIrreversible = Regex("(?i)\\b(send|pay|delete|uninstall|checkout|confirm)\\b").containsMatchIn(target)
                        )
                    )
                )
            }
        }

        // Type text on active screen ("type Hello world", "likho Hello")
        val typeMatch = Regex("^(?:please\\s+)?(?:type|enter|write|input|likho)\\s+(.+)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (typeMatch != null) {
            val text = typeMatch.groupValues[1].trim().trim('"', '\'')
            if (text.isNotEmpty() && !lower.contains("note")) {
                return AutomationPlan(
                    planId = nextId(),
                    rawCommand = trimmed,
                    normalizedIntent = "TYPE_ON_SCREEN",
                    summary = "Locate active input box and enter '$text'.",
                    language = if (isHindi) "hi" else "en",
                    requiresAccessibility = true,
                    isMultiStep = false,
                    steps = listOf(
                        AutomationStep(
                            stepIndex = 0,
                            action = AutomationActionType.TYPE_TEXT,
                            description = "Type '$text' into input field",
                            inputText = text,
                            expectedTextOnScreen = text
                        )
                    )
                )
            }
        }

        // Open generic app / unknown app when phrased as operator launch ("open <AppName>" or "<AppName> kholo")
        val openAppMatch = Regex("^(?:please\\s+)?(?:open|launch)\\s+([a-zA-Z0-9 ._-]{2,40})$", RegexOption.IGNORE_CASE).find(trimmed)
            ?: Regex("^([a-zA-Z0-9 ._-]{2,40})\\s+(?:kholo|open\\s+karo|launch\\s+karo)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (openAppMatch != null) {
            val appName = openAppMatch.groupValues[1].trim()
            if (appName.isNotEmpty()) {
                return AutomationPlan(
                    planId = nextId(),
                    rawCommand = trimmed,
                    normalizedIntent = "OPEN_APP_VERIFIED",
                    summary = "Launch '$appName' and verify foreground window.",
                    language = if (isHindi) "hi" else "en",
                    requiresAccessibility = false,
                    requiresAppLaunch = true,
                    targetAppName = appName,
                    steps = listOf(
                        AutomationStep(
                            stepIndex = 0,
                            action = AutomationActionType.OPEN_APP,
                            description = "Launch '$appName'",
                            targetText = appName
                        )
                    )
                )
            }
        }

        return null
    }

    private fun parseWhatsAppMultiStep(raw: String): Pair<String, String>? {
        val lower = raw.lowercase(Locale.ENGLISH)
        if (!lower.contains("whatsapp") && !lower.contains("whats app") && !lower.contains("watsapp")) {
            return null
        }

        // Pattern A (ki/that form): "WhatsApp par Rahul ko message bhejo ki Hello"
        val hinglishKiPattern = Regex(
            "(?i)(?:whatsapp|whats\\s*app|watsapp)(?:\\s+(?:app|open|kholo|khol|launch|start|kar|karo|karke|jaakar|jake|par|pe|mein|aur|and|then|please))*\\s+([a-zA-Z][a-zA-Z\\s]{0,28}?)\\s+ko\\s+(?:message\\s+)?(?:bhejo|send\\s*karo|bhej\\s*do)\\s+(?:ki|that|:)\\s*(.+)$"
        )
        hinglishKiPattern.find(raw)?.let { m ->
            val contact = m.groupValues[1].trim()
            val message = m.groupValues[2].trim().trim('"', '\'')
            if (contact.isNotBlank() && message.isNotBlank()) {
                return contact to message
            }
        }

        // Pattern B: "WhatsApp kholo aur Rahul ko Hello message bhejo"
        val hinglishPattern = Regex(
            "(?i)(?:whatsapp|whats\\s*app|watsapp)(?:\\s+(?:app|open|kholo|khol|launch|start|kar|karo|karke|jaakar|jake|par|pe|mein|aur|and|then|please))*\\s+([a-zA-Z][a-zA-Z\\s]{0,28}?)\\s+ko\\s+(.+?)\\s+(?:message\\s+)?(?:bhejo|send\\s*karo|likh\\s*kar\\s*bhejo|bhej\\s*do)$"
        )
        hinglishPattern.find(raw)?.let { m ->
            val contact = m.groupValues[1].trim()
            val message = m.groupValues[2].trim().trim('"', '\'')
                .removePrefix("ki ").trim()
            if (contact.isNotBlank() && message.isNotBlank() && !message.equals("message", ignoreCase = true)) {
                return contact to message
            }
        }

        // Pattern C: "Open WhatsApp and send Hello to Rahul" / "Send Hello to Rahul on WhatsApp"
        val englishPattern = Regex(
            "(?i)(?:open\\s+(?:whatsapp|whats\\s*app)\\s+(?:and\\s+)?)?send\\s+(?:a\\s+message\\s+)?['\"]?(.+?)['\"]?\\s+to\\s+([a-zA-Z][a-zA-Z\\s]{0,28}?)(?:\\s+on\\s+(?:whatsapp|whats\\s*app))?$"
        )
        englishPattern.find(raw)?.let { m ->
            val message = m.groupValues[1].trim()
            val contact = m.groupValues[2].trim()
            if (contact.isNotBlank() && message.isNotBlank()) {
                return contact to message
            }
        }

        return null
    }

    private fun extractYouTubeQuery(raw: String): String {
        return raw
            .replace(Regex("(?i)^(?:please\\s+)?(?:yadu[,:\\s]+)?(?:open|launch|start|kholo)?\\s*(?:my\\s+)?(?:youtube|you\\s*tube|yt)\\s*(?:open\\s+karo|kholo)?\\s*(?:and|aur|&|par|pe|mein|then)?\\s*"), " ")
            .replace(Regex("(?i)\\b(youtube|you\\s*tube|yt|search|karo|dhundo|khojo|dikhao|open|launch|kholo|and|aur|on|in|par|pe|for|please)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractChromeQuery(raw: String): String {
        return raw
            .replace(Regex("(?i)^(?:please\\s+)?(?:yadu[,:\\s]+)?(?:open|launch|kholo)?\\s*(?:google\\s+)?(?:chrome|browser)\\s*(?:open\\s+karo|kholo)?\\s*(?:and|aur|&|mein|par|pe|then)?\\s*"), " ")
            .replace(Regex("(?i)\\b(chrome|browser|search|karo|find|look\\s+up|open|kholo|and|aur|on|in|par|pe|mein|for|please)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun singleGesturePlan(
        rawCommand: String,
        intent: String,
        action: AutomationActionType,
        desc: String,
        isHindi: Boolean
    ): AutomationPlan {
        return AutomationPlan(
            planId = nextId(),
            rawCommand = rawCommand,
            normalizedIntent = intent,
            summary = desc,
            language = if (isHindi) "hi" else "en",
            requiresAccessibility = true,
            isMultiStep = false,
            steps = listOf(
                AutomationStep(
                    stepIndex = 0,
                    action = action,
                    description = desc
                )
            )
        )
    }

    private fun cleanTargetPhrase(raw: String): String {
        return raw.trim()
            .trim('"', '\'')
            .replace(Regex("(?i)\\b(button|icon|tab|option|par|pe)\\s*$"), "")
            .trim()
    }

    private fun detectHindiOrHinglish(lower: String): Boolean {
        return lower.any { it in '\u0900'..'\u097F' } ||
            Regex("\\b(kya|kholo|karo|bhejo|dikhao|padho|dikh|raha|niche|neeche|upar|wapas|aur|par|mein|ko|ruk|band)\\b")
                .containsMatchIn(lower)
    }

    private fun nextId(): String = "plan-${UUID.randomUUID().toString().take(8)}"
}
