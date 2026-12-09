package com.example.model

data class VoiceProfile(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val pitch: Float,
    val rate: Float,
    val preferFemaleHint: Boolean,
    val preferredLocalePrefix: String? = null,
) {
    companion object {
        // 12 selectable Aetheron voice profiles (exceeds minimum 10 requirement)
        val CURATED_VOICES: List<VoiceProfile> = listOf(
            VoiceProfile("sovereign_sapphire", "Sovereign Sapphire", "Balanced royal clarity", 1.00f, 1.00f, false),
            VoiceProfile("celestial_nova", "Celestial Nova", "Bright, warm & expressive", 1.14f, 1.04f, true),
            VoiceProfile("royal_baritone", "Royal Baritone", "Deep authoritative resonance", 0.82f, 0.94f, false),
            VoiceProfile("aurora_silk", "Aurora Silk", "Smooth, poised assistant tone", 1.08f, 0.98f, true),
            VoiceProfile("aether_sage", "Aether Sage", "Calm analytical cadence", 0.92f, 0.90f, false),
            VoiceProfile("vespera_alto", "Vespera Alto", "Rich velvety mid-range", 0.96f, 1.00f, true),
            VoiceProfile("orion_deep", "Orion Deep", "Measured command presence", 0.76f, 0.92f, false),
            VoiceProfile("lyra_crisp", "Lyra Crisp", "Fast & articulate briefing", 1.18f, 1.16f, true),
            VoiceProfile("kannada_nadini", "Nadini Kannada", "Tuned for Kannada & Indic clarity", 1.04f, 0.96f, true, "kn"),
            VoiceProfile("indica_warm", "Indica Warm", "Natural South-Asian cadence", 0.98f, 0.98f, false, "en-IN"),
            VoiceProfile("nexus_echo", "Nexus Studio", "Crisp futuristic precision", 1.05f, 1.10f, false),
            VoiceProfile("seraphina_calm", "Seraphina Calm", "Gentle evening reflection", 1.02f, 0.86f, true),
        )

        fun fromId(id: String): VoiceProfile =
            CURATED_VOICES.firstOrNull { it.id == id } ?: CURATED_VOICES.first()
    }
}
