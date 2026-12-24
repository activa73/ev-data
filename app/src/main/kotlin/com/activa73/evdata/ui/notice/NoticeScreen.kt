package com.activa73.evdata.ui.notice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticeScreen(
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notice d’utilisation") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NoticeCard(
                title = "À quoi sert EV Data ?",
                body = "EV Data est une application compagnon pour véhicule électrique. " +
                    "Son cœur est le récapitulatif de vos trajets, de vos recharges et de vos coûts : " +
                    "un journal de bord et un bilan pour suivre votre utilisation au quotidien.",
            )
            NoticeCard(
                title = "Tableau de bord",
                body = "Il affiche les informations du véhicule (statut, batterie, autonomie, kilométrage), " +
                    "la fraîcheur des données et le dernier trajet enregistré. " +
                    "L’icône Actualiser relance une lecture de la télémétrie, et la carte du véhicule ouvre ses détails. " +
                    "La barre du bas donne accès à Accueil, Trajets, Recharges et Stats ; les Réglages et la Notice sont accessibles par l’icône Réglages.",
            )
            NoticeCard(
                title = "Enregistrer un trajet",
                body = "Appuyez sur le bouton vert « Démarrer le trajet » pour lancer l’enregistrement GPS, " +
                    "puis sur le bouton rouge « Arrêter le trajet » à l’arrivée. " +
                    "Un trajet peut aussi démarrer automatiquement lorsque la télémétrie détecte un déplacement hors charge, " +
                    "et s’arrêter après une immobilisation prolongée (10 minutes par défaut). " +
                    "L’enregistrement nécessite la localisation précise et affiche une notification permanente.",
            )
            NoticeCard(
                title = "Journal des trajets",
                body = "Les trajets sont classés du plus récent au plus ancien. Filtrez par période " +
                    "(Semaine, Mois, Année, Total) et par catégorie (Tous, PERSO, PRO). " +
                    "Le total en haut résume la distance, la durée, la consommation moyenne et le coût. " +
                    "Un appui sur une carte ouvre le détail (carte, vitesses, dénivelé, énergie, catégorie) ; " +
                    "un appui long permet de supprimer un trajet.",
            )
            NoticeCard(
                title = "Recharges",
                body = "Les recharges enregistrées sont listées dans le journal des recharges. " +
                    "Vous pouvez filtrer par période et par lieu, puis modifier la catégorie " +
                    "(DOMICILE, TRAVAIL, texte libre ou Non catégorisée) et le coût. " +
                    "Le total en haut affiche l’énergie et le coût.",
            )
            NoticeCard(
                title = "Statistiques & bilans",
                body = "Les statistiques permettent de comparer vos usages sur la semaine, le mois, l’année ou tout l’historique : " +
                    "distance, consommation, énergie, coûts et répartition des recharges.",
            )
            NoticeCard(
                title = "Données, confidentialité et synchronisation",
                body = "Les trajets et recharges sont enregistrés d’abord localement sur le téléphone (mode hors-ligne), " +
                    "puis synchronisés avec votre espace Supabase lorsqu’une connexion est disponible. " +
                    "Le statut de synchronisation est indiqué sur les cartes et dans les journaux. " +
                    "Les réglages (source de télémétrie, tarifs électricité, couleur de l’interface) sont accessibles dans « Réglages ».",
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Avertissement — application indépendante",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = "EV Data est une application non officielle, indépendante et non affiliée à Renault. " +
                            "Elle n’est ni associée, ni sponsorisée, ni approuvée par Renault. " +
                            "Les marques Renault, R5 et leurs logos appartiennent à leurs propriétaires respectifs.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Les données véhicule proviennent de l’API Renault Kamereon ou de sources locales " +
                            "(GPS, saisie manuelle) et peuvent être incomplètes ou indisponibles. " +
                            "L’application ne contrôle pas le véhicule et ne remplace pas les dispositifs officiels " +
                            "de sécurité ou de régulation de recharge.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(
    title: String,
    body: String,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = body, style = MaterialTheme.typography.bodySmall)
        }
    }
}
