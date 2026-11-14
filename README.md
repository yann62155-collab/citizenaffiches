# Citizen Affiches — NeoForge 21.1.215 / Minecraft 1.21.1

Affiches murales pour le serveur RP Citizen.

## Compilation
```
./gradlew build        (Windows : gradlew.bat build)
```
Le JAR sort dans `build/libs/citizenaffiches-1.1.0.jar`. À installer **sur le serveur ET chez les joueurs**.

## En jeu
- **Craft** : `ficelle · papier · ficelle` / `papier · papier · papier` → 2 affiches vierges.
- **Pose** : uniquement sur la face d'un bloc plein (mur, à côté d'une porte…). Elle tombe si le mur disparaît.
- **Lecture** : regarder l'affiche à moins de 2,5 blocs → l'image s'ouvre en grand.
  Reculer d'**1 bloc** → elle se range. Pour la relire, détourner le regard puis la regarder à nouveau.
- **Imprimer (opérateurs)** : clic droit main vide sur l'affiche → éditeur avec la liste des images + champ pour une URL.
- **Recopier (joueurs)** : 1 affiche imprimée + 1 colorant noir (ou poche d'encre) + 1 à 7 affiches vierges
  → autant de copies. L'originale est rendue.
- Une affiche cassée garde son image (on peut la déplacer).

## Commandes (op niveau 2 par défaut)
| Commande | Effet |
|---|---|
| `/affiche image <nom, site:… ou URL>` | imprime l'image sur l'affiche regardée |
| `/affiche effacer` | vide l'affiche regardée |
| `/affiche info` | indique l'image de l'affiche regardée |
| `/affiche donner <joueurs> <nombre> <nom ou URL>` | donne des affiches déjà imprimées |

## Site des affiches (port 30089)
Le site démarre tout seul avec le serveur : **http://mc312.boxtoplay.com:30089**
- Identifiant : `conseil royal` — Mot de passe : `2007` (modifiables dans la config serveur)
- Créez un dossier par joueur si vous voulez, glissez-déposez vos images (PNG/JPG, 8 Mo max).
- Chaque image donne un **code jeu** `site:dossier/image.png` (copié automatiquement) et un lien direct.
- Les images sont gardées sur le serveur dans `citizenaffiches_images/` : elles ne disparaissent plus.
- Le code jeu ne contient pas l'adresse du serveur : il reste valable si l'IP ou le domaine change.
- « Remplacer une image du même nom » : met à jour l'image sans changer le code, donc toutes les
  affiches qui l'utilisent changent (les joueurs la voient après reconnexion).
- En jeu, l'éditeur (clic droit sur une affiche) liste les images du site, marquées `[dossier]`.
- 5 mauvais mots de passe = blocage 10 minutes pour cette adresse IP.

⚠ Le port **30089** doit être ouvert/attribué chez BoxToPlay. Les jeux des joueurs téléchargent les images
depuis `adressePublique` (par défaut `mc312.boxtoplay.com`, modifiable dans la config serveur si le serveur change).

## Ajouter des images (autres façons)
1. **Dans le mod** : déposer un PNG dans `src/main/resources/assets/citizenaffiches/textures/affiches/`
   puis recompiler. Nom : `mon_image.png` → clé `mon_image`.
2. **Sans recompiler** : un pack de ressources (idéal : pack serveur imposé) contenant
   `assets/<namespace>/textures/affiches/<nom>.png` → clé `<namespace>:<nom>`.
3. **Image web** : `https://…/image.png` (PNG ou JPG, 6 Mo et 4096 px max). Désactivable dans la config serveur.

Taille conseillée : 256×352 (portrait) ou plus ; n'importe quel ratio est accepté.
Fournies : `avis_recherche`, `decret_royal`, `taverne`.

## Configuration
- `serverconfig/citizenaffiches-server.toml` (dans le monde) : `niveauPermission`, `autoriserUrl`,
  section `[site]` : `actif`, `port`, `identifiant`, `motDePasse`, `adressePublique`, `tailleMaxMo`
- `config/citizenaffiches-client.toml` (chaque joueur) : `distanceOuverture`, `distanceRecul`, `tailleEcran`, `texteAide`
