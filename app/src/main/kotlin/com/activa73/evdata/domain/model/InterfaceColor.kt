package com.activa73.evdata.domain.model

/**
 * Coloris officiels de la Renault 5 E-Tech electric, utilisés comme teinte d'accent de l'interface.
 * [paintCode] est le code peinture constructeur Renault (Renault ne publie pas de référence RAL officielle).
 */
enum class InterfaceColor(val label: String, val paintCode: String) {
    JAUNE_POP("Jaune Pop", "EQJ"),
    VERT_POP("Vert Pop", "DQL"),
    BLEU_NOCTURNE("Bleu Nocturne", "RRE"),
    BLANC_NACRE("Blanc Nacré", "QNC"),
    NOIR_ETOILE("Noir Étoilé", "GNE"),
    ROUGE_FLAMME("Rouge Flamme", "NNP"),
    GRIS_SCHISTE("Gris Schiste", "KQG"),
    ;

    companion object {
        val DEFAULT = BLEU_NOCTURNE
    }
}
