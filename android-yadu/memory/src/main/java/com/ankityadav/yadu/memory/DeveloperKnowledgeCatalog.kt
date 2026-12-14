package com.ankityadav.yadu.memory

import com.ankityadav.yadu.core.DeveloperIdentity

data class DeveloperKnowledgeSeed(
    val id: String,
    val question: String,
    val alternativeQuestions: List<String>,
    val answer: String,
    val category: String,
    val language: String,
    val isVerified: Boolean = true,
    val isPublic: Boolean = true
)

/**
 * Verified-only permanent catalog for YaduDeveloperKnowledge.
 * Strictly contains ONLY verified developer & YADU AI architectural facts.
 * Zero invented education, degrees, awards, or unverified personal history.
 */
object DeveloperKnowledgeCatalog {
    const val SCOPE_PUBLIC_DEVELOPER = "PUBLIC_DEVELOPER_KNOWLEDGE"
    const val SCOPE_PRIVATE_PERSONAL = "PRIVATE_PERSONAL_KNOWLEDGE"

    val CATEGORIES: List<String> = listOf(
        "Developer Identity",
        "Creator and Founder",
        "Ankit Yadav Introduction",
        "Education",
        "Technical Skills",
        "Programming Languages",
        "Projects",
        "Achievements",
        "YADU AI Development",
        "YADU AI Features",
        "Technology and Architecture",
        "Vision and Future Plans"
    )

    private const val VERIFIED_IDENTITY_EN =
        "I am ${DeveloperIdentity.ASSISTANT_NAME} (${DeveloperIdentity.APP_NAME}), a Personal AI Voice Assistant for Android created and developed by ${DeveloperIdentity.DEVELOPER_NAME}, ${DeveloperIdentity.ROLE}, from ${DeveloperIdentity.ORIGIN}."
    private const val VERIFIED_IDENTITY_HI =
        "Main ${DeveloperIdentity.ASSISTANT_NAME} (${DeveloperIdentity.APP_NAME}) hoon — ek Android Personal AI Voice Assistant jise ${DeveloperIdentity.ORIGIN} ke ${DeveloperIdentity.DEVELOPER_NAME} (${DeveloperIdentity.ROLE}) ne develop kiya hai."
    private const val VERIFIED_STACK_EN =
        "${DeveloperIdentity.APP_NAME} is built for ${DeveloperIdentity.PLATFORM} using a ${DeveloperIdentity.ARCHITECTURE} architecture with ${DeveloperIdentity.AI_TECH_LABEL}, Room local storage, Android Keystore encryption, Kotlin, and Jetpack Compose."
    private const val VERIFIED_NO_UNVERIFIED_PERSONAL_EN =
        "I only share verified facts provided about ${DeveloperIdentity.DEVELOPER_NAME}: he is the ${DeveloperIdentity.ROLE} of ${DeveloperIdentity.APP_NAME} from ${DeveloperIdentity.ORIGIN}, building Local-First Android AI software. Detailed personal history not explicitly verified by the developer is kept private and never guessed."

    val SEEDS: List<DeveloperKnowledgeSeed> = listOf(
        // 1. Developer Identity (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-id-01",
            question = "Who developed you?",
            alternativeQuestions = listOf("who made this app", "who coded you", "who built this assistant", "developer name"),
            answer = VERIFIED_IDENTITY_EN,
            category = "Developer Identity",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-id-02",
            question = "Who is your developer?",
            alternativeQuestions = listOf("tell me your developer name", "name of your developer", "who is behind yadu"),
            answer = "My developer is ${DeveloperIdentity.DEVELOPER_NAME}, the ${DeveloperIdentity.ROLE} of ${DeveloperIdentity.APP_NAME}, from ${DeveloperIdentity.ORIGIN}.",
            category = "Developer Identity",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-id-03",
            question = "Tumhe kisne banaya?",
            alternativeQuestions = listOf("aapko kisne banaya", "yadu ko kisne banaya", "kisne banaya hai tumhe"),
            answer = VERIFIED_IDENTITY_HI,
            category = "Developer Identity",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-id-04",
            question = "Yadu ko kisne develop kiya?",
            alternativeQuestions = listOf("yadu ai kisne develop kiya", "app kisne develop kiya", "kisne develop kiya"),
            answer = VERIFIED_IDENTITY_HI,
            category = "Developer Identity",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-id-05",
            question = "Developer kaun hai?",
            alternativeQuestions = listOf("aapka developer kaun hai", "yadu ka developer kaun hai", "is app ka developer kaun"),
            answer = "Mere developer ${DeveloperIdentity.DEVELOPER_NAME} hain — ${DeveloperIdentity.APP_NAME} ke ${DeveloperIdentity.ROLE}, jo ${DeveloperIdentity.ORIGIN} se hain.",
            category = "Developer Identity",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-id-06",
            question = "Where is the developer of Yadu AI from?",
            alternativeQuestions = listOf("where is ankit yadav from", "developer location", "ankit yadav kahan ke hain"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME}, Founder & Lead Developer of ${DeveloperIdentity.APP_NAME}, is from ${DeveloperIdentity.ORIGIN}.",
            category = "Developer Identity",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-id-07",
            question = "क्या तुम बता सकते हो तुम्हारा डेवलपर कौन है?",
            alternativeQuestions = listOf("तुम्हें किसने बनाया", "यदु एआई को किसने बनाया"),
            answer = VERIFIED_IDENTITY_HI,
            category = "Developer Identity",
            language = "hi"
        ),

        // 2. Creator and Founder (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-cf-01",
            question = "Who created Yadu?",
            alternativeQuestions = listOf("who created yadu ai", "who is the creator of yadu"),
            answer = "${DeveloperIdentity.ASSISTANT_NAME} (${DeveloperIdentity.APP_NAME}) was created by ${DeveloperIdentity.DEVELOPER_NAME}, ${DeveloperIdentity.ROLE}.",
            category = "Creator and Founder",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-cf-02",
            question = "Who built Yadu AI?",
            alternativeQuestions = listOf("who engineered yadu ai", "who assembled yadu ai"),
            answer = "${DeveloperIdentity.APP_NAME} was built by ${DeveloperIdentity.DEVELOPER_NAME} on ${DeveloperIdentity.PLATFORM} using a ${DeveloperIdentity.ARCHITECTURE} architecture.",
            category = "Creator and Founder",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-cf-03",
            question = "Who is the founder of Yadu AI?",
            alternativeQuestions = listOf("yadu ai founder", "who founded yadu", "founder of yadu"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} is the ${DeveloperIdentity.ROLE} of ${DeveloperIdentity.APP_NAME}.",
            category = "Creator and Founder",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-cf-04",
            question = "Tumhara creator kaun hai?",
            alternativeQuestions = listOf("aapka creator kaun hai", "yadu ka creator kaun hai", "creator kaun"),
            answer = "Mere creator aur founder ${DeveloperIdentity.DEVELOPER_NAME} hain (${DeveloperIdentity.ORIGIN}).",
            category = "Creator and Founder",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-cf-05",
            question = "Yadu AI ka founder kaun hai?",
            alternativeQuestions = listOf("yadu ka founder kaun", "founder kaun hai", "malik kaun hai"),
            answer = "${DeveloperIdentity.APP_NAME} ke ${DeveloperIdentity.ROLE} ${DeveloperIdentity.DEVELOPER_NAME} hain.",
            category = "Creator and Founder",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-cf-06",
            question = "Who owns Yadu AI?",
            alternativeQuestions = listOf("who leads yadu ai", "who is the lead developer of yadu ai"),
            answer = "${DeveloperIdentity.APP_NAME} is founded and led by ${DeveloperIdentity.DEVELOPER_NAME}, ${DeveloperIdentity.ROLE}.",
            category = "Creator and Founder",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-cf-07",
            question = "Yadu AI ko kisne shuru kiya?",
            alternativeQuestions = listOf("yadu project kisne start kiya", "kisne banaya yadu ai"),
            answer = "${DeveloperIdentity.APP_NAME} ko ${DeveloperIdentity.DEVELOPER_NAME} ne shuru aur develop kiya hai, jo ${DeveloperIdentity.ORIGIN} se hain.",
            category = "Creator and Founder",
            language = "hinglish"
        ),

        // 3. Ankit Yadav Introduction (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-ay-01",
            question = "Who is Ankit Yadav?",
            alternativeQuestions = listOf("ankit yadav", "who is ankit", "do you know ankit yadav"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} is the ${DeveloperIdentity.ROLE} of ${DeveloperIdentity.APP_NAME} (${DeveloperIdentity.ASSISTANT_NAME}), a ${DeveloperIdentity.ARCHITECTURE} ${DeveloperIdentity.CATEGORY} for ${DeveloperIdentity.PLATFORM}, from ${DeveloperIdentity.ORIGIN}.",
            category = "Ankit Yadav Introduction",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ay-02",
            question = "Ankit Yadav kaun hain?",
            alternativeQuestions = listOf("ankit yadav kaun hai", "ankit kaun hain", "ankit ji kaun hain"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME}, ${DeveloperIdentity.APP_NAME} (${DeveloperIdentity.ASSISTANT_NAME}) ke ${DeveloperIdentity.ROLE} hain, jo ${DeveloperIdentity.ORIGIN} se hain aur Android par Local-First Personal AI Voice Assistant build karte hain.",
            category = "Ankit Yadav Introduction",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ay-03",
            question = "Tell me about Ankit Yadav",
            alternativeQuestions = listOf("introduce ankit yadav", "information about ankit yadav", "ankit yadav bio"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} from ${DeveloperIdentity.ORIGIN} is the ${DeveloperIdentity.ROLE} behind ${DeveloperIdentity.APP_NAME} — a ${DeveloperIdentity.PLATFORM} Personal AI Voice Assistant built with ${DeveloperIdentity.ARCHITECTURE} and ${DeveloperIdentity.AI_TECH_LABEL}.",
            category = "Ankit Yadav Introduction",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ay-04",
            question = "Ankit Yadav ke baare mein batao",
            alternativeQuestions = listOf("ankit yadav ka parichay", "ankit ke baare mein kuch batao", "ankit yadav intro"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} (${DeveloperIdentity.ORIGIN}) ${DeveloperIdentity.APP_NAME} ke ${DeveloperIdentity.ROLE} hain. Unhone Yadu ko ek offline-first, privacy-focused Android Personal AI Voice Assistant ke roop mein banaya hai.",
            category = "Ankit Yadav Introduction",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ay-05",
            question = "Developer ke baare mein batao",
            alternativeQuestions = listOf("apne developer ke baare mein batao", "creator ke baare mein batao", "tell me about your developer"),
            answer = "${DeveloperIdentity.APP_NAME} ke developer ${DeveloperIdentity.DEVELOPER_NAME} hain (${DeveloperIdentity.ROLE}, ${DeveloperIdentity.ORIGIN}). Unhone Yadu ko local memory, voice automation aur open-weight AI principles ke saath Android ke liye banaya hai.",
            category = "Ankit Yadav Introduction",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ay-06",
            question = "What does Ankit Yadav do?",
            alternativeQuestions = listOf("what is ankit yadav role", "what is the developer role", "what is the developer's role", "ankit yadav profession"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} serves as the ${DeveloperIdentity.ROLE} of ${DeveloperIdentity.APP_NAME}, designing and building the ${DeveloperIdentity.PLATFORM} ${DeveloperIdentity.CATEGORY}.",
            category = "Ankit Yadav Introduction",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ay-07",
            question = "Ankit Yadav kaun se app ke developer hain?",
            alternativeQuestions = listOf("ankit yadav ne kaun sa app banaya", "ankit yadav ka product kya hai"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME}, ${DeveloperIdentity.APP_NAME} (${DeveloperIdentity.ASSISTANT_NAME}) — ek Local-First Personal AI Voice Assistant — ke ${DeveloperIdentity.ROLE} hain.",
            category = "Ankit Yadav Introduction",
            language = "hinglish"
        ),

        // 4. Education (7 entries - STRICT VERIFIED FACTS ONLY)
        DeveloperKnowledgeSeed(
            id = "dk-ed-01",
            question = "What is Ankit Yadav's education?",
            alternativeQuestions = listOf("ankit yadav education", "ankit yadav degree", "where did ankit yadav study"),
            answer = "Specific college, school, or degree records for ${DeveloperIdentity.DEVELOPER_NAME} are not stored in the verified public developer registry, so I will not guess or invent them. Verified facts confirm he is the ${DeveloperIdentity.ROLE} of ${DeveloperIdentity.APP_NAME} from ${DeveloperIdentity.ORIGIN}.",
            category = "Education",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ed-02",
            question = "Ankit Yadav ne kahan se padhai ki hai?",
            alternativeQuestions = listOf("ankit yadav ki padhai", "ankit yadav qualification", "developer education"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} ki specific college ya degree details verified developer database mein add nahi ki gayi hain, isliye main koi unverified jankari nahi banaunga. Verified record ke mutabik woh ${DeveloperIdentity.ORIGIN} se ${DeveloperIdentity.APP_NAME} ke ${DeveloperIdentity.ROLE} hain.",
            category = "Education",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ed-03",
            question = "Which college did Ankit Yadav attend?",
            alternativeQuestions = listOf("ankit yadav university", "ankit yadav college name"),
            answer = "No specific university or college name has been published in the verified developer knowledge database for ${DeveloperIdentity.DEVELOPER_NAME}. Only verified developer identity and ${DeveloperIdentity.APP_NAME} engineering facts are shared.",
            category = "Education",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ed-04",
            question = "Does Ankit Yadav hold a degree?",
            alternativeQuestions = listOf("what degree does your developer have", "ankit yadav academic background"),
            answer = "Academic degree details are not listed in the verified ${DeveloperIdentity.APP_NAME} developer knowledge database, and I never fabricate unverified educational credentials.",
            category = "Education",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ed-05",
            question = "Ankit Yadav ki qualification kya hai?",
            alternativeQuestions = listOf("developer ki qualification", "ankit kitna padhe hain"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} ki formal qualification public developer database mein verified record ke roop mein darj nahi hai; verified info yeh hai ki woh ${DeveloperIdentity.APP_NAME} ke ${DeveloperIdentity.ROLE} hain.",
            category = "Education",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ed-06",
            question = "Where can personal education files be stored?",
            alternativeQuestions = listOf("how to add education info to yadu", "update developer education"),
            answer = "A user can store their own verified personal education documents in Personal Yadu Customization (Settings), which stays isolated in private user knowledge separate from public developer facts.",
            category = "Education",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ed-07",
            question = "Kya tum developer ki unverified personal history bata sakte ho?",
            alternativeQuestions = listOf("guess developer background", "invent developer history"),
            answer = "Nahi. ${DeveloperIdentity.APP_NAME} strictly verified developer facts hi batata hai aur kabhi bhi unverified education, achievements ya personal history invent nahi karta.",
            category = "Education",
            language = "hinglish"
        ),

        // 5. Technical Skills (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-ts-01",
            question = "Ankit Yadav ki skills kya hain?",
            alternativeQuestions = listOf("developer skills", "what are ankit yadav skills", "ankit ki technical skills"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} builds on verified capabilities demonstrated in ${DeveloperIdentity.APP_NAME}: Android application engineering, Jetpack Compose UI, Local-First AI architecture, Open-Weight AI model integration, voice & speech pipelines, Room database storage, and Android Keystore security.",
            category = "Technical Skills",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ts-02",
            question = "What are Ankit Yadav's technical skills?",
            alternativeQuestions = listOf("ankit yadav tech stack", "what does ankit yadav specialize in"),
            answer = "Based on the verified ${DeveloperIdentity.APP_NAME} architecture, ${DeveloperIdentity.DEVELOPER_NAME}'s engineering focus spans Android development, Jetpack Compose, Local-First AI orchestration, Open-Weight AI Models, local RAG/knowledge indexing, Room persistence, and device automation.",
            category = "Technical Skills",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ts-03",
            question = "Does Ankit Yadav build Android apps?",
            alternativeQuestions = listOf("is ankit yadav an android developer", "android development experience"),
            answer = "Yes. ${DeveloperIdentity.DEVELOPER_NAME} is the ${DeveloperIdentity.ROLE} of ${DeveloperIdentity.APP_NAME}, a modular multi-module Android application.",
            category = "Technical Skills",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ts-04",
            question = "Does Ankit Yadav work on AI assistants?",
            alternativeQuestions = listOf("ai engineering skills of ankit", "local ai expertise"),
            answer = "Yes. ${DeveloperIdentity.DEVELOPER_NAME} designed ${DeveloperIdentity.APP_NAME} as a ${DeveloperIdentity.ARCHITECTURE} ${DeveloperIdentity.CATEGORY} supporting ${DeveloperIdentity.AI_TECH_LABEL} and on-device voice automation.",
            category = "Technical Skills",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ts-05",
            question = "Kya Ankit Yadav offline AI aur voice systems par kaam karte hain?",
            alternativeQuestions = listOf("ankit yadav ai work", "ankit voice assistant skills"),
            answer = "Haan, ${DeveloperIdentity.DEVELOPER_NAME} ne ${DeveloperIdentity.APP_NAME} ko ${DeveloperIdentity.ARCHITECTURE} aur ${DeveloperIdentity.AI_TECH_LABEL} par adharit Android Personal AI Voice Assistant ke roop mein banaya hai.",
            category = "Technical Skills",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ts-06",
            question = "What security skills are reflected in Yadu AI?",
            alternativeQuestions = listOf("how does ankit handle security", "privacy skills in yadu"),
            answer = "${DeveloperIdentity.APP_NAME} demonstrates Android Keystore AES-GCM local encryption, permission-gated voice actions, scoped personal knowledge isolation, and zero hardcoded secrets.",
            category = "Technical Skills",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ts-07",
            question = "What UI technology does the developer use on Android?",
            alternativeQuestions = listOf("android ui stack of yadu", "jetpack compose used in yadu"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} built the ${DeveloperIdentity.APP_NAME} interface in Jetpack Compose with Material 3 and a custom Siri Prism canvas.",
            category = "Technical Skills",
            language = "en"
        ),

        // 6. Programming Languages (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-pl-01",
            question = "Which programming languages are used in Yadu AI?",
            alternativeQuestions = listOf("what languages does yadu ai use", "programming languages in yadu"),
            answer = "The ${DeveloperIdentity.APP_NAME} Android codebase is primarily written in Kotlin (with Jetpack Compose & Gradle Kotlin DSL), alongside TypeScript for the browser preview parity engine and C++/JNI hooks for optional local model runtime.",
            category = "Programming Languages",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pl-02",
            question = "Is Yadu AI written in Kotlin?",
            alternativeQuestions = listOf("does yadu use kotlin", "kotlin in yadu ai"),
            answer = "Yes. All 14 native Android modules of ${DeveloperIdentity.APP_NAME} are written in Kotlin targeting Android SDK 35 and JVM 17.",
            category = "Programming Languages",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pl-03",
            question = "Yadu AI kis programming language mein bana hai?",
            alternativeQuestions = listOf("yadu kis language mein code hua hai", "kaun si programming language use hui"),
            answer = "${DeveloperIdentity.APP_NAME} ka Android app Kotlin aur Jetpack Compose mein bana hai, aur Chrome Preview parity layer TypeScript aur React mein implemented hai.",
            category = "Programming Languages",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pl-04",
            question = "Does Ankit Yadav use Kotlin and TypeScript?",
            alternativeQuestions = listOf("ankit yadav coding languages", "which languages does the developer code in"),
            answer = "Verified project codebases authored for ${DeveloperIdentity.APP_NAME} use Kotlin for native Android modules and TypeScript for the web preview engine.",
            category = "Programming Languages",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pl-05",
            question = "Does Yadu AI use Java or Kotlin?",
            alternativeQuestions = listOf("java vs kotlin in yadu", "android language in yadu"),
            answer = "${DeveloperIdentity.APP_NAME} is implemented in Kotlin on top of the Android 17 JVM toolchain, rather than legacy Java.",
            category = "Programming Languages",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pl-06",
            question = "Are C++ or native bindings used for open-weight AI models?",
            alternativeQuestions = listOf("native runtime language in yadu", "llama cpp language"),
            answer = "${DeveloperIdentity.APP_NAME} includes local runtime compatibility hooks for GGUF open-weight models alongside its deterministic Kotlin NLP core.",
            category = "Programming Languages",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pl-07",
            question = "Kya Yadu AI mein SQL use hota hai?",
            alternativeQuestions = listOf("database language in yadu", "room sqlite in yadu"),
            answer = "Haan, local storage aur developer/personal knowledge retrieval ke liye Android Room (SQLite) aur SQL queries Kotlin DAOs ke through use hoti hain.",
            category = "Programming Languages",
            language = "hinglish"
        ),

        // 7. Projects (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-pr-01",
            question = "What projects has Ankit Yadav built?",
            alternativeQuestions = listOf("ankit yadav projects", "projects by ankit yadav"),
            answer = "The flagship verified project by ${DeveloperIdentity.DEVELOPER_NAME} is ${DeveloperIdentity.APP_NAME} (${DeveloperIdentity.ASSISTANT_NAME}), a Local-First Personal AI Voice Assistant for Android.",
            category = "Projects",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pr-02",
            question = "Ankit Yadav ke projects kya hain?",
            alternativeQuestions = listOf("ankit ne kaun se projects banaye hain", "developer projects"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} ka verified flagship project ${DeveloperIdentity.APP_NAME} (${DeveloperIdentity.ASSISTANT_NAME}) hai — jo ek Local-First Android Personal AI Voice Assistant hai.",
            category = "Projects",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pr-03",
            question = "What is Yadu AI?",
            alternativeQuestions = listOf("explain yadu ai", "about yadu ai", "yadu ai kya hai"),
            answer = "${DeveloperIdentity.APP_NAME} is a ${DeveloperIdentity.CATEGORY} for ${DeveloperIdentity.PLATFORM} created by ${DeveloperIdentity.DEVELOPER_NAME}. It uses a ${DeveloperIdentity.ARCHITECTURE} design with ${DeveloperIdentity.AI_TECH_LABEL}, voice control, local memory, personal document RAG, and Spotify playlist integration.",
            category = "Projects",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pr-04",
            question = "Yadu AI project ka main goal kya hai?",
            alternativeQuestions = listOf("purpose of yadu ai project", "yadu ai ka uddeshya kya hai"),
            answer = "${DeveloperIdentity.APP_NAME} ka main goal users ko ek privacy-first, fast aur intelligent personal voice assistant dena hai jo Android device par locally kaam kare.",
            category = "Projects",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pr-05",
            question = "Is Yadu AI an open-source or personal AI project?",
            alternativeQuestions = listOf("yadu ai project type", "about yadu project"),
            answer = "${DeveloperIdentity.APP_NAME} is a ${DeveloperIdentity.CATEGORY} developed by ${DeveloperIdentity.DEVELOPER_NAME} focusing on ${DeveloperIdentity.ARCHITECTURE} privacy and ${DeveloperIdentity.AI_TECH_LABEL}.",
            category = "Projects",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pr-06",
            question = "What modules exist inside the Yadu AI project?",
            alternativeQuestions = listOf("yadu ai project structure", "modules in yadu ai"),
            answer = "The Android project includes modular packages for :app, :core, :voice, :wakeword, :speech, :intelligence, :memory, :automation, :devicecontrol, :whatsapp, :calling, :online, :customization, and :ui.",
            category = "Projects",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-pr-07",
            question = "Are there other unverified projects attributed to Ankit Yadav?",
            alternativeQuestions = listOf("other startups by ankit yadav", "unlisted projects"),
            answer = "Only ${DeveloperIdentity.APP_NAME} is verified inside the developer knowledge database; unverified external projects are not claimed or invented.",
            category = "Projects",
            language = "en"
        ),

        // 8. Achievements (7 entries - STRICT VERIFIED FACTS ONLY)
        DeveloperKnowledgeSeed(
            id = "dk-ac-01",
            question = "What are Ankit Yadav's achievements?",
            alternativeQuestions = listOf("ankit yadav achievements", "ankit yadav awards", "developer awards"),
            answer = "No external awards or certificates are listed in the verified developer database, and I never invent achievements. His verified engineering achievement reflected here is founding and building ${DeveloperIdentity.APP_NAME} — a 14-module Local-First Android AI Voice Assistant.",
            category = "Achievements",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ac-02",
            question = "Ankit Yadav ki achievements kya hain?",
            alternativeQuestions = listOf("ankit yadav ko kaun se awards mile", "developer achievements"),
            answer = "External awards ya unverified records developer database mein store nahi hain, isliye main koi fake achievement nahi bataunga. Verified engineering milestone yeh hai ki unhone ${DeveloperIdentity.APP_NAME} ko 14-module Local-First Android AI assistant ke roop mein build kiya hai.",
            category = "Achievements",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ac-03",
            question = "Has Yadu AI won any hackathon or prize?",
            alternativeQuestions = listOf("yadu ai awards", "ankit yadav hackathon"),
            answer = "There is no verified hackathon or prize record in the developer knowledge database. Only verified product and engineering facts about ${DeveloperIdentity.APP_NAME} are stored.",
            category = "Achievements",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ac-04",
            question = "What has Yadu AI accomplished technically?",
            alternativeQuestions = listOf("yadu ai technical milestones", "what makes yadu ai special"),
            answer = "${DeveloperIdentity.APP_NAME} integrates on-device speech recognition, deterministic NLP & math solving, Keystore-encrypted personal knowledge RAG (XLSX/DOCX/CSV/PDF), automated calling/WhatsApp confirmation flows, alarms, and Spotify playlist voice control.",
            category = "Achievements",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ac-05",
            question = "Kya Ankit Yadav ke paas koi patent ya publication hai?",
            alternativeQuestions = listOf("ankit yadav publications", "ankit yadav patents"),
            answer = "Is vishay par koi verified record developer database mein maujood nahi hai, isliye main sirf verified facts hi share karta hoon.",
            category = "Achievements",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ac-06",
            question = "Why don't you list unverified awards for Ankit Yadav?",
            alternativeQuestions = listOf("why no awards listed", "strict developer verification"),
            answer = "Yadu enforces strict anti-hallucination rules on developer identity: only explicitly verified facts are answered, and personal/historical claims are never fabricated.",
            category = "Achievements",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ac-07",
            question = "Yadu AI ki sabse badi technical strength kya hai?",
            alternativeQuestions = listOf("biggest strength of yadu ai", "yadu ki khasiyat"),
            answer = "${DeveloperIdentity.APP_NAME} ki sabse badi strength iska ${DeveloperIdentity.ARCHITECTURE} design hai jisme user ka personal data aur documents device par hi encrypted rehte hain.",
            category = "Achievements",
            language = "hinglish"
        ),

        // 9. YADU AI Development (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-dv-01",
            question = "Why was Yadu AI created?",
            alternativeQuestions = listOf("why did ankit build yadu", "yadu ai kyun banaya gaya", "reason behind yadu ai"),
            answer = "${DeveloperIdentity.APP_NAME} was created by ${DeveloperIdentity.DEVELOPER_NAME} to provide a private, fast, ${DeveloperIdentity.ARCHITECTURE} Personal AI Voice Assistant on ${DeveloperIdentity.PLATFORM} that works locally without locking user memory inside external cloud accounts.",
            category = "YADU AI Development",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-dv-02",
            question = "Who designed Yadu AI?",
            alternativeQuestions = listOf("who designed the ui of yadu", "who architected yadu ai"),
            answer = "${DeveloperIdentity.APP_NAME} was designed and architected by ${DeveloperIdentity.DEVELOPER_NAME}, ${DeveloperIdentity.ROLE}, featuring a calm dark Siri-inspired orb interface and modular Android packages.",
            category = "YADU AI Development",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-dv-03",
            question = "Yadu AI ko kyun banaya gaya?",
            alternativeQuestions = listOf("yadu banane ka reason", "ankit yadav ne yadu kyun banaya"),
            answer = "${DeveloperIdentity.DEVELOPER_NAME} ne ${DeveloperIdentity.APP_NAME} isliye banaya taaki Android users ko ek fast, offline-first aur customizable personal assistant mile jo Hindi, Hinglish aur English samjhe aur privacy protect kare.",
            category = "YADU AI Development",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-dv-04",
            question = "What platform was Yadu AI developed for?",
            alternativeQuestions = listOf("which os does yadu support", "is yadu an android app"),
            answer = "${DeveloperIdentity.APP_NAME} is built primarily for ${DeveloperIdentity.PLATFORM} (Android 8.0 / SDK 26+ up to SDK 35), with a synchronized web preview engine.",
            category = "YADU AI Development",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-dv-05",
            question = "What does the name YADU represent?",
            alternativeQuestions = listOf("meaning of yadu", "what is yadu assistant name"),
            answer = "${DeveloperIdentity.APP_NAME} is the application brand and ${DeveloperIdentity.ASSISTANT_NAME} is the voice assistant identity created by ${DeveloperIdentity.DEVELOPER_NAME}.",
            category = "YADU AI Development",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-dv-06",
            question = "When was Yadu AI started?",
            alternativeQuestions = listOf("yadu ai release date", "creation date of yadu"),
            answer = "Exact founding dates beyond repository build history are not claimed unless verified; ${DeveloperIdentity.APP_NAME} is actively developed by ${DeveloperIdentity.DEVELOPER_NAME} for ${DeveloperIdentity.PLATFORM}.",
            category = "YADU AI Development",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-dv-07",
            question = "Kaise kaam karta hai Yadu AI ka development structure?",
            alternativeQuestions = listOf("how is yadu ai structured", "how was yadu developed"),
            answer = "${DeveloperIdentity.APP_NAME} 14 modular Android Gradle subprojects par build hua hai taaki voice, memory, intelligence, device control, aur Spotify playback cleanly separated rahein.",
            category = "YADU AI Development",
            language = "hinglish"
        ),

        // 10. YADU AI Features (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-ft-01",
            question = "What features does Yadu AI have?",
            alternativeQuestions = listOf("yadu ai features", "list features of yadu"),
            answer = "${DeveloperIdentity.APP_NAME} supports voice commands in English, Hindi, and Hinglish, offline math/unit conversion, local personal memory, Personal Knowledge Base (Excel/DOCX/CSV/PDF RAG), trusted-contact calling & WhatsApp prep, smart alarms, device controls, and Spotify favourite playlist voice control.",
            category = "YADU AI Features",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ft-02",
            question = "Does Yadu AI support Hindi and Hinglish?",
            alternativeQuestions = listOf("can yadu speak hindi", "kya yadu hinglish samajhta hai"),
            answer = "Yes! ${DeveloperIdentity.ASSISTANT_NAME} natively understands English, Hindi, and Hinglish voice commands and replies in the user's preferred language.",
            category = "YADU AI Features",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ft-03",
            question = "Yadu AI mein kaun-kaun se features hain?",
            alternativeQuestions = listOf("yadu kya kya kar sakta hai", "features batao"),
            answer = "${DeveloperIdentity.ASSISTANT_NAME} voice commands se Spotify favourite playlist play/pause/skip kar sakta hai, trusted contacts ko call/WhatsApp prepare karta hai, Excel/DOCX personal documents se jawab deta hai, alarms aur timers set karta hai, aur offline maths solve karta hai.",
            category = "YADU AI Features",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ft-04",
            question = "Can Yadu AI play Spotify playlists by voice?",
            alternativeQuestions = listOf("does yadu support spotify", "spotify feature in yadu"),
            answer = "Yes. Yadu AI features a dedicated 'My Favourite Music' Spotify integration with voice commands to play your saved playlist, pause, resume, skip tracks, and shuffle.",
            category = "YADU AI Features",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ft-05",
            question = "Can Yadu AI answer questions from uploaded documents?",
            alternativeQuestions = listOf("personal knowledge feature", "excel docx rag in yadu"),
            answer = "Yes. Personal Yadu Customization lets users upload Excel (.xlsx/.csv), DOCX, TXT, or PDF files locally, preview facts, encrypt them via Android Keystore, and query them by voice.",
            category = "YADU AI Features",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ft-06",
            question = "Kya Yadu bina internet ke calculations aur device controls kar sakta hai?",
            alternativeQuestions = listOf("offline features of yadu", "kya torch aur maths offline chalte hain"),
            answer = "Haan, flashlight, volume, battery status, local alarms, developer knowledge, personal knowledge RAG, aur smart algebra/calculus calculations bina internet ke kaam karte hain.",
            category = "YADU AI Features",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ft-07",
            question = "Can users customize permissions in Yadu AI?",
            alternativeQuestions = listOf("privacy controls in yadu", "settings permissions in yadu"),
            answer = "Yes. Every capability (Microphone, App Launch, Online Search, Contacts, Phone Calling, WhatsApp, and Timers/Alarms) can be toggled individually in YADU Settings.",
            category = "YADU AI Features",
            language = "en"
        ),

        // 11. Technology and Architecture (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-ta-01",
            question = "What technologies were used to build Yadu?",
            alternativeQuestions = listOf("tech stack of yadu ai", "what technology powers yadu"),
            answer = VERIFIED_STACK_EN,
            category = "Technology and Architecture",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ta-02",
            question = "Is Yadu AI offline or online?",
            alternativeQuestions = listOf("does yadu need internet", "yadu offline hai ya online", "is yadu offline"),
            answer = "${DeveloperIdentity.APP_NAME} is ${DeveloperIdentity.ARCHITECTURE} (offline-first): its core voice intelligence, personal memory, developer knowledge, math solver, and device actions run locally on your Android device, while optional online actions like Spotify playback, YouTube/Google search, and weather use internet when permitted.",
            category = "Technology and Architecture",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ta-03",
            question = "What is the architecture of Yadu AI?",
            alternativeQuestions = listOf("explain yadu ai architecture", "how does yadu architecture work"),
            answer = "${DeveloperIdentity.APP_NAME} follows a clean 14-module ${DeveloperIdentity.ARCHITECTURE} Android architecture separating :core contracts, :intelligence routing, :memory (Room + Android Keystore AES-GCM), :voice/:speech/:wakeword audio, :automation/:devicecontrol, :online (Spotify & web utilities), and Jetpack Compose :ui.",
            category = "Technology and Architecture",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ta-04",
            question = "What AI technology does Yadu AI use?",
            alternativeQuestions = listOf("does yadu use open weight models", "which ai model does yadu use"),
            answer = "${DeveloperIdentity.APP_NAME} uses a deterministic local-first intelligence pipeline paired with support for ${DeveloperIdentity.AI_TECH_LABEL} (such as Qwen2.5, Gemma 3, FunctionGemma, and EmbeddingGemma Q4 GGUF profiles) — requiring zero cloud LLM API keys.",
            category = "Technology and Architecture",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ta-05",
            question = "Yadu AI offline kaam karta hai ya online?",
            alternativeQuestions = listOf("yadu bina internet ke chalta hai kya", "offline ya online"),
            answer = "${DeveloperIdentity.APP_NAME} ek Local-First AI assistant hai: iske core features, personal memory, developer knowledge, math solver aur local document RAG offline kaam karte hain, aur Spotify/YouTube/Weather jaise optional online features internet aur permission ke saath chalte hain.",
            category = "Technology and Architecture",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ta-06",
            question = "How does Yadu separate public developer facts from private user data?",
            alternativeQuestions = listOf("public vs private knowledge isolation", "does developer db contain user files"),
            answer = "${DeveloperIdentity.APP_NAME} stores verified developer identity in the public 'YaduDeveloperKnowledge' database (${SCOPE_PUBLIC_DEVELOPER}), strictly isolated from private uploaded user documents and personal memories (${SCOPE_PRIVATE_PERSONAL}).",
            category = "Technology and Architecture",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-ta-07",
            question = "How is personal data encrypted inside Yadu AI?",
            alternativeQuestions = listOf("yadu encryption", "keystore in yadu ai"),
            answer = "Sensitive personal memories, uploaded document facts, and Spotify session tokens are encrypted locally using Android Keystore AES-256-GCM via KeystoreCryptoManager.",
            category = "Technology and Architecture",
            language = "en"
        ),

        // 12. Vision and Future Plans (7 entries)
        DeveloperKnowledgeSeed(
            id = "dk-vf-01",
            question = "What is the vision of Yadu AI?",
            alternativeQuestions = listOf("yadu ai vision", "goal of yadu ai"),
            answer = "${DeveloperIdentity.APP_NAME}'s vision is a deeply personal, trustworthy ${DeveloperIdentity.CATEGORY} on ${DeveloperIdentity.PLATFORM} powered by ${DeveloperIdentity.ARCHITECTURE} and ${DeveloperIdentity.AI_TECH_LABEL}, where users own their data, voice workflows, and knowledge.",
            category = "Vision and Future Plans",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-vf-02",
            question = "What are the future plans for Yadu AI?",
            alternativeQuestions = listOf("yadu ai roadmap", "upcoming features in yadu"),
            answer = "${DeveloperIdentity.APP_NAME} is designed to expand deeper on-device open-weight model execution, richer local document intelligence, hands-free voice routines, and broader media/device automation — all while staying local-first.",
            category = "Vision and Future Plans",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-vf-03",
            question = "Yadu AI ka future plan aur vision kya hai?",
            alternativeQuestions = listOf("yadu aage kya naya layega", "yadu ka vision kya hai"),
            answer = "${DeveloperIdentity.APP_NAME} ka vision ek aisa private aur fast Android Personal AI Assistant banana hai jo open-weight local models ke saath user ki personal knowledge, voice automation aur music workflows ko bina cloud dependency ke chalaye.",
            category = "Vision and Future Plans",
            language = "hinglish"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-vf-04",
            question = "Why focus on local-first AI instead of cloud AI?",
            alternativeQuestions = listOf("benefit of local first ai", "why offline first in yadu"),
            answer = "Local-first AI protects user privacy, eliminates mandatory cloud API keys, reduces latency for everyday device/voice actions, and keeps personal knowledge under the user's physical control.",
            category = "Vision and Future Plans",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-vf-05",
            question = "Why support open-weight AI models in Yadu AI?",
            alternativeQuestions = listOf("role of open weight models in yadu", "open weight ai vision"),
            answer = "Supporting ${DeveloperIdentity.AI_TECH_LABEL} ensures transparency, offline capability on modern Android hardware, and independence from proprietary cloud lock-in.",
            category = "Vision and Future Plans",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-vf-06",
            question = "Will Yadu AI stay privacy-focused in the future?",
            alternativeQuestions = listOf("yadu privacy commitment", "future privacy policy of yadu"),
            answer = "Yes. Privacy-first, user-controlled permissions, Keystore-encrypted local storage, and explicit confirmation before sensitive actions are foundational design principles of ${DeveloperIdentity.APP_NAME}.",
            category = "Vision and Future Plans",
            language = "en"
        ),
        DeveloperKnowledgeSeed(
            id = "dk-vf-07",
            question = "Kya Yadu AI har user ke liye customizable rahega?",
            alternativeQuestions = listOf("customization vision of yadu", "personalization future"),
            answer = "Haan, ${DeveloperIdentity.DEVELOPER_NAME} ne ${DeveloperIdentity.APP_NAME} ko multi-profile isolation ke saath design kiya hai taaki har user apna personal knowledge base, voice personality aur Spotify playlist alag se customize kar sake.",
            category = "Vision and Future Plans",
            language = "hinglish"
        )
    )
}
