# Politique de confidentialité – RDP Client

*Dernière mise à jour : 11 décembre 2026* · [English version below](#privacy-policy--rdp-client)

RDP Client est une application Android qui permet de se connecter à ses propres ordinateurs avec le
protocole Bureau à distance (RDP). Elle est développée par un particulier (maelmo248) et son code
source est public : https://github.com/maelmo248/RDP-Client-App

## Ce que l'application ne fait pas

- Elle ne collecte **aucune donnée personnelle** et n'envoie **rien** au développeur ni à un tiers.
- Pas de compte, pas de publicité, pas de statistiques d'utilisation, pas de traceur, pas de suivi.

## Données enregistrées sur le téléphone

Les ordinateurs que vous ajoutez (nom, adresse, port, nom d'utilisateur, domaine, mot de passe et
réglages) et les paramètres de l'application sont enregistrés **uniquement sur votre téléphone**.
Les mots de passe sont chiffrés avec une clé du Keystore Android. Ces données sont exclues des
sauvegardes Android et des transferts vers un autre appareil.

Elles sont supprimées quand vous supprimez un ordinateur dans l'application, ou quand vous
désinstallez l'application.

## Données échangées pendant une connexion

Quand vous vous connectez, l'application communique **directement** avec l'ordinateur (ou la
passerelle Bureau à distance) dont vous avez saisi l'adresse : image de l'écran, clavier, souris,
son et, si l'option est activée, texte du presse-papiers. Ces échanges sont chiffrés par le
protocole RDP (TLS/NLA) et ne passent par aucun serveur du développeur.

## Recherche sur le réseau

La fonction « Rechercher sur le réseau » interroge les appareils de votre réseau Wi-Fi local pour
trouver les PC dont le Bureau à distance est activé (port 3389) et afficher leur nom. Le résultat
reste sur le téléphone.

## Autorisations

- **Internet / réseau local** : se connecter à vos ordinateurs et les rechercher sur le Wi-Fi.
- **Notifications** : afficher « Connecté à … » pendant qu'une session reste ouverte en arrière-plan.
- **Service de premier plan** : garder la session ouverte quand vous passez brièvement dans une
  autre application ; la session se ferme depuis la notification ou depuis l'application.

## Enfants

L'application n'est pas destinée aux enfants.

## Contact

Pour toute question : https://github.com/maelmo248/RDP-Client-App/issues

---

# Privacy Policy – RDP Client

*Last updated: December 11, 2026*

RDP Client is an Android app that connects to your own computers using the Remote Desktop
Protocol (RDP). It is developed by an individual (maelmo248) and its source code is public:
https://github.com/maelmo248/RDP-Client-App

**No data collection.** The app collects no personal data and sends nothing to the developer or to
any third party. No account, no ads, no analytics, no tracking.

**Data stored on the phone.** The computers you add (name, address, port, user name, domain,
password and settings) and the app settings are stored only on your phone. Passwords are encrypted
with an Android Keystore key. This data is excluded from Android backups and device transfers, and
is deleted when you delete a computer in the app or uninstall the app.

**During a connection**, the app communicates directly with the computer (or Remote Desktop
Gateway) whose address you entered: screen image, keyboard, mouse, sound and, if enabled, clipboard
text. This traffic is encrypted by the RDP protocol (TLS/NLA) and never goes through any server of
the developer.

**Network search** queries devices on your local Wi-Fi network to find PCs with Remote Desktop
turned on (port 3389) and show their names. Results stay on the phone.

**Permissions**: Internet / local network (connect to and find your computers), notifications
(“Connected to …” while a session stays open), foreground service (keeps the session open while you
briefly switch to another app; it can be closed from the notification or the app).

**Children**: the app is not directed at children.

**Contact**: https://github.com/maelmo248/RDP-Client-App/issues
