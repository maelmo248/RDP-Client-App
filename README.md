<p align="center">
  <img src="docs/logo.svg" width="112" alt="Logo RDP Client">
</p>

<h1 align="center">RDP Client</h1>

<p align="center">
  Client <b>Bureau à distance (RDP)</b> pour Android, simple et moderne.<br>
  Kotlin · Jetpack Compose · Material 3 · moteur <a href="https://github.com/FreeRDP/FreeRDP">FreeRDP 3</a>
</p>

<p align="center">
  <a href="../../actions/workflows/build.yml"><img src="../../actions/workflows/build.yml/badge.svg" alt="Build"></a>
</p>

---

## Aperçu

> Ces images sont des **maquettes** fidèles à l'interface de l'appli (mêmes couleurs, icônes et
> textes), pas des captures d'écran réelles. Le bureau Windows affiché est fictif.

| Accueil | Paramètres | Session en portrait + clavier |
|:---:|:---:|:---:|
| <img src="docs/accueil.svg" width="250"> | <img src="docs/parametres.svg" width="250"> | <img src="docs/session-portrait.svg" width="250"> |

**Session en paysage**, barre d'outils ouverte :

<p align="center"><img src="docs/session-paysage.svg" width="780"></p>

## Fonctionnalités

### Ordinateurs enregistrés
- Nom, adresse IP ou nom d'hôte, port, utilisateur, **mot de passe chiffré** (Keystore Android), domaine.
- **Passerelle Bureau à distance** (RD Gateway) pour se connecter depuis Internet.
- Modifier, dupliquer, supprimer ; les plus récemment utilisés apparaissent en premier.
- **Recherche sur le réseau** : détecte les PC du Wi-Fi qui ont le Bureau à distance activé
  (port 3389) et affiche leur vrai nom Windows. Un appui suffit pour les ajouter.

### Options par ordinateur
- Résolution **adaptée à l'écran** (avec 3 niveaux de netteté) ou fixe (1280×720 à 2560×1440…).
- Mise à l'échelle Windows (auto ou 100 à 300 %), profondeur de couleurs.
- Son sur le téléphone, sur le PC ou désactivé ; presse-papiers partagé.
- Sécurité NLA / TLS / RDP, gestion des certificats, session console (admin).
- Performances : pipeline graphique GFX, fond d'écran, thèmes, lissage des polices, animations…

### Portrait et paysage
- L'écran suit le téléphone. Avec « Adapter le bureau à la rotation », **le bureau Windows se
  redimensionne lui-même** en portrait ou en paysage.
- Rotation verrouillée sur le téléphone ? Un bouton en haut de l'écran **force le paysage** (et revient en portrait).
- Orientation par défaut réglable (paysage par défaut), et par ordinateur.

### Souris et gestes
- **Pavé tactile** (comme Moonlight) : le pointeur reproduit le mouvement du doigt, où qu'il soit posé.
  Sensibilité et accélération réglables dans les paramètres de l'appli.
- Ou **tactile direct** : le clic se fait là où on touche.

| Geste | Action |
|---|---|
| Toucher | Clic gauche |
| Appui à 2 doigts | Clic droit |
| Appui long puis glisser | Glisser-déposer |
| Glisser à 2 doigts | Molette (défilement) |
| Pincer | Zoom |
| Glisser à 3 doigts | Déplacer la vue zoomée |
| **Appui à 3 ou 4 doigts** | **Afficher / masquer le clavier** |

Souris et claviers physiques (USB, Bluetooth, Samsung DeX) sont pris en charge.

### Clavier
- Saisie dans toutes les langues (accents, emoji) via Unicode.
- Barre de touches au-dessus du clavier : **Copier, Coller**, Échap, Tab, Ctrl, Alt, Maj, Win
  (touches « collantes » : Ctrl puis C = Ctrl+C), flèches, Début/Fin, Page préc./suiv., F1–F12, Impr. écran.
- Menu **⚡ Raccourcis** : Alt+Tab, menu Démarrer, afficher le bureau, Explorateur, capture d'écran,
  gestionnaire des tâches, Ctrl+Alt+Suppr…

### Pendant la session
- **La session reste ouverte en arrière-plan** avec une notification « Connecté à … » :
  on peut aller dans une autre appli (par exemple pour coller un texte copié sur le PC) et revenir
  sans se reconnecter. Bouton « Déconnecter » directement dans la notification.
- Copier-coller de texte dans les deux sens entre le PC et le téléphone.
- Reconnexion automatique si le réseau coupe brièvement.

### Paramètres de l'appli
Sensibilité du pavé, accélération, sens du défilement, vibrations, orientation par défaut,
écran toujours allumé, thème clair / sombre / système, reconnexion automatique, nom du téléphone vu par Windows.

## Compiler l'appli

**Prérequis** : [Android Studio](https://developer.android.com/studio) (récent), Python 3, un téléphone Android 10 ou plus récent.

1. Cloner le dépôt :
   ```
   git clone https://github.com/maelmo248/RDP-Client-App.git
   ```
2. Récupérer le moteur FreeRDP déjà compilé (un seul script, aucune compilation C) :
   ```
   python native/get-freerdp-libs.py
   ```
   Ajouter `--emulator` pour tester aussi sur l'émulateur d'Android Studio.
   Voir [`native/README.md`](native/README.md) pour compiler FreeRDP soi-même.
3. Ouvrir le dossier dans Android Studio, laisser Gradle se synchroniser
   (Android Studio propose d'installer le SDK Android 17 / API 37 si besoin), puis ▶ **Run**.

En ligne de commande, sans Android Studio : `gradle wrapper` une fois (Gradle 9.4+), puis `./gradlew assembleDebug`.

**Sans rien installer** : l'onglet [Actions](../../actions) compile l'APK automatiquement à chaque
modification ; il est téléchargeable dans les *Artifacts* du dernier « Build APK ».

## Côté PC Windows

*Paramètres > Système > Bureau à distance* : **Activé** (Windows Pro, Entreprise ou Éducation).
Le téléphone doit être sur le même réseau que le PC, ou passer par un VPN ou une passerelle RD.

## Organisation du code

```
app/src/main/java/com/example/rdpclient/
├── data/       Device (un ordinateur), stockage JSON chiffré, paramètres de l'appli
├── rdp/        RdpSession (une connexion), options FreeRDP, recherche réseau, touches
├── session/    écran de session, vue du bureau et gestes, barre d'outils, service de premier plan
└── ui/         accueil, formulaire, paramètres, recherche réseau, thème
app/src/main/java/com/freerdp/freerdpcore/services/LibFreeRDP.java   pont Java ↔ FreeRDP (JNI)
native/          récupération ou compilation des bibliothèques FreeRDP
docs/            logo et aperçus
```

## Crédits

- [FreeRDP](https://github.com/FreeRDP/FreeRDP) (licence Apache 2.0) : moteur RDP. Les bibliothèques
  utilisées par défaut proviennent de l'APK [aFreeRDP publié sur F-Droid](https://f-droid.org/packages/com.freerdp.afreerdp/).
- Icônes : formes inspirées de Material Symbols (Google, licence Apache 2.0).
