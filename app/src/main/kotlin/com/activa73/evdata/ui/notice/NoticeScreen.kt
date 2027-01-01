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
import com.activa73.evdata.BuildConfig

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
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "EV Data ${BuildConfig.VERSION_NAME} " +
                            "(versionCode ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Date de compilation : ${BuildConfig.BUILD_DATE}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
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
                    "La barre du bas donne accès à Accueil, Trajets, Recharges et Stats ; l’icône Réglages ouvre les Réglages et l’icône ? ouvre cette notice. " +
                    "En cas de synchronisation en attente, la flèche circulaire devant la pastille relance immédiatement la synchronisation. " +
                    "Un widget Android peut aussi afficher les informations essentielles sur l’écran d’accueil.",
            )
            NoticeCard(
                title = "Enregistrer un trajet",
                body = "Appuyez sur le bouton vert « Démarrer le trajet » pour lancer l’enregistrement GPS, " +
                    "puis sur le bouton rouge « Arrêter le trajet » à l’arrivée. " +
                    "Un trajet peut aussi démarrer automatiquement lorsque la télémétrie détecte un déplacement hors charge, " +
                    "et s’arrêter après une immobilisation prolongée (2 minutes par défaut, " +
                    "10 minutes si le Bluetooth du véhicule reste connecté). " +
                    "L’enregistrement nécessite la localisation précise et affiche une notification permanente.",
            )
            NoticeCard(
                title = "Journal des trajets et carte",
                body = "Les trajets sont classés du plus récent au plus ancien. Filtrez par période " +
                    "(Semaine, Mois, Année, Total) et par catégorie (Tous, PERSO, PRO). " +
                    "Le total en haut résume la distance, la durée, la consommation moyenne et le coût. " +
                    "Un appui sur une carte ouvre le détail : carte du parcours avec modes Vitesse, Dénivelé " +
                    "et Conso / Regen. Les extrémités sont marquées par un drapeau vert au départ et un drapeau à damier à l’arrivée. " +
                    "En mode Conso / Regen, la légende indique rouge = consommation, vert = régénération, bleu = quasi roue libre. " +
                    "Le détail affiche aussi les courbes vitesse, puissance et altitude. Sur la carte, touchez un point pour le retrouver sur le graphique ; " +
                    "sur le graphique, pincez à deux doigts pour zoomer, déplacez à deux doigts pour parcourir " +
                    "le trajet et utilisez « Réinitialiser » pour revenir à la vue complète. " +
                    "Sous la date du détail, un badge indique la source des données (OBD2 ou Kamereon) lorsque celle-ci est connue, " +
                    "et le bouton « GPX » exporte le tracé du trajet au format GPX. " +
                    "Un appui long sur un trajet permet de le supprimer.",
            )
            NoticeCard(
                title = "Télémétrie OBD2",
                body = "Dans « Réglages avancés », la source de télémétrie peut être Renault Kamereon ou OBD2. " +
                    "Pour OBD2, recherchez et enregistrez l’adresse MAC du dongle Bluetooth SPP, activez la télémétrie OBD2, " +
                    "puis utilisez « Réinitialiser la connexion OBD » en cas de besoin. " +
                    "La lecture est strictement en lecture seule UDS 0x22 ; les DIDs exclus et le VIN sont filtrés. " +
                    "L’état de connexion, le détail et le motif d’une erreur éventuelle sont affichés dans la carte OBD2. " +
                    "Pendant une lecture « OBD capture », l’OBD n’est pas interrogé par le tableau de bord : la télémétrie bascule sur Kamereon si configuré, " +
                    "sinon elle est indisponible, puis revient automatiquement à l’OBD à la fin de la capture.",
            )
            NoticeCard(
                title = "OBD capture",
                body = "« OBD capture » est un outil de diagnostic avancé accessible depuis « Réglages avancés » avec un code d’accès. " +
                    "Il utilise l’adresse MAC OBD enregistrée dans les réglages. La lecture simple interroge un ECU et un DID UDS 0x22 et affiche le résultat sous le champ DID ; " +
                    "l’historique des lectures simples est conservé en mémoire. " +
                    "Les fichiers de paramètres .csv et .csp (Car Scanner) peuvent être importés ; tous les paramètres sont cochés par défaut, " +
                    "puis peuvent être ajustés (case « Tout sélectionner ») pour une lecture continue " +
                    "(cadence réglable, 80 ms minimum, durée entre 2 lectures d’un même paramètre affichée selon le nombre de paramètres sélectionnés). " +
                    "Pendant la capture, la lecture continue est maintenue en veille par une notification permanente ; " +
                    "en cas de coupure Bluetooth, une reconnexion automatique unique est tentée pour reprendre l’acquisition. " +
                    "Les options « Capture audio » et « Capture GPS » (point environ toutes les secondes, GPS sinon réseau) sont disponibles ; " +
                    "à l’arrêt de la lecture continue, la liste des paramètres acquis est enregistrée automatiquement dans le stockage de l’application " +
                    "au format CSV 29bit (réimportable) ; l’export enregistre aussi le CSV et cette liste, " +
                    "plus l’audio .m4a et le GPX si les options sont cochées, dans un dossier choisi ; une lecture simple produit un simple CSV. " +
                    "Les journaux, l’audio et le GPS restent locaux, en mémoire ou dans le stockage de l’application, sans envoi cloud.",
            )
            NoticeCard(
                title = "Recharges",
                body = "Les recharges enregistrées sont listées dans le journal des recharges. " +
                    "Vous pouvez filtrer par période et par lieu, puis modifier la catégorie " +
                    "(DOMICILE, TRAVAIL, texte libre ou Non catégorisée) et le coût. " +
                    "Le total en haut affiche l’énergie et le coût. Un appui sur une recharge ouvre le détail " +
                    "avec la courbe de niveau de charge et de puissance : pincez à deux doigts pour zoomer, " +
                    "déplacez à deux doigts pour parcourir la courbe et touchez un point pour afficher ses valeurs.",
            )
            NoticeCard(
                title = "Statistiques & bilans",
                body = "Les statistiques permettent de comparer vos usages sur la semaine, le mois, l’année ou tout l’historique : " +
                    "distance, consommation, énergie, coûts et répartition des recharges. Filtrez par conducteur ou par lieu " +
                    "et choisissez la métrique affichée (trajets, distance, durée, consommation avec part de traction estimée, " +
                    "énergie brute / récupérée, recharges, énergie rechargée, coût). Utilisez « Exporter en Excel » " +
                    "pour enregistrer, ouvrir ou partager un classeur contenant les trajets et les recharges.",
            )
            NoticeCard(
                title = "Graphiques et info-bulles",
                body = "Sur les graphiques Stats, Trajet et Recharge, touchez une barre ou un point pour afficher une info-bulle " +
                    "avec les valeurs détaillées. Faites glisser le doigt pour suivre les barres ou les points, " +
                    "touchez à nouveau le même élément ou touchez ailleurs pour fermer l’info-bulle. " +
                    "Le défilement vertical de l’écran reste disponible.",
            )
            NoticeCard(
                title = "Données, confidentialité et synchronisation",
                body = "Les trajets et recharges sont enregistrés d’abord localement sur le téléphone (mode hors-ligne), " +
                    "puis synchronisés avec votre espace Supabase lorsqu’une connexion est disponible. " +
                    "Le statut de synchronisation est indiqué sur les cartes et dans les journaux ; une flèche circulaire permet de relancer une synchronisation en attente. " +
                    "La sauvegarde et la restauration permettent d’exporter ou d’importer les trajets, recharges et réglages " +
                    "(sans les identifiants Renault ni le compte partagé).",
            )
            NoticeCard(
                title = "Réglages et personnalisation",
                body = "Dans « Réglages », choisissez la couleur de l’interface, le prénom du conducteur, le compte partagé, " +
                    "les identifiants My Renault, les tarifs d’électricité et les notifications. " +
                    "Dans « Avancé », configurez la source de télémétrie (Mock de démonstration, Renault Kamereon ou OBD2), " +
                    "la configuration Renault avancée, le diagnostic Kamereon avec résumé lisible des erreurs, " +
                    "l’adresse MAC du dongle OBD, l’accès à OBD capture, l’adresse MAC Bluetooth du véhicule, " +
                    "le démarrage automatique des trajets et les autorisations ou l’optimisation batterie nécessaires.",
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
                        text = "Les données véhicule proviennent de l’API Renault Kamereon, du dongle OBD2 ou de sources locales " +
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
