# Citizen Affiches — NeoForge 21.1.215 / Minecraft 1.21.1

Affiches murales pour le serveur RP Citizen.

## Compilation
```
./gradlew build        (Windows : gradlew.bat build)
```
Le JAR sort dans `build/libs/citizenaffiches-1.4.0.jar`. À installer **sur le serveur ET chez les joueurs**.

## En jeu
- **Craft** : `ficelle · papier · ficelle` / `papier · papier · papier` → 2 affiches vierges.
- **Pose** : uniquement sur la face d'un bloc plein (mur, à côté d'une porte…). Elle tombe si le mur disparaît.
- **Lecture** : l'image se voit directement sur le mur, dans le cadre de l'affiche. Rien ne s'ouvre à l'écran.
- **Imprimer (opérateurs)** : clic droit main vide sur l'affiche → éditeur avec la liste des images + champ pour une URL.
- **Recopier (joueurs)** : 1 affiche imprimée + 1 colorant noir (ou poche d'encre) + 1 à 7 affiches vierges
  → autant de copies. L'originale est rendue.
- **Tableau d'affichage** : 4 blocs de large × 3 de haut, 12 affiches (une par bloc).
  Craft : `planche · planche · planche` / `planche · papier · planche` / `bâton · vide · bâton`.
  Il se pose au sol ou contre un mur ; le bloc cliqué est sur la rangée du bas.
  - Clic droit avec une affiche imprimée → accrochée dans la case visée.
  - Clic droit main vide → décrochée, par celui qui l'a accrochée, celui qui a posé le tableau ou un opérateur.
  - Opérateurs : clic droit main vide sur une case libre → éditeur d'image.
  - Casser le tableau rend le tableau et toutes ses affiches.
- Une affiche cassée garde son image (on peut la déplacer).

## Images des joueurs
Tout joueur peut importer ses propres images :
```
/images import "https://lien-direct-vers-l-image.png"
```
- Le serveur télécharge **uniquement des images** (PNG, JPG, GIF, BMP) : le type annoncé par le site
  et la signature réelle du fichier sont vérifiés, puis l'image est réenregistrée en PNG.
  Les liens vers une page web, un autre type de fichier ou une adresse locale/privée sont refusés.
- L'image est rangée sur le site dans un dossier au nom du joueur (ex. `ishawakiii`).
- Le joueur reçoit la commande prête à l'emploi : cliquer la met dans le chat, `[Copier]` la copie.
- Un joueur peut mettre **ses** images sur les affiches **qu'il a posées** (pas celles des autres).
  Les affiches posées avant la version 1.2 n'ont pas de propriétaire : seul le Conseil peut les modifier.
- `/images liste` : ses images avec la commande cliquable — `/images supprimer <image>` : en supprimer une.
- Limites (config `[joueurs]`) : 20 images par joueur, 30 s entre deux imports.

## Commandes (op niveau 2 par défaut)
| Commande | Effet |
|---|---|
| `/affiche image <nom, site:… ou URL>` | imprime l'image sur l'affiche regardée |
| `/affiche effacer` | vide l'affiche regardée |
| `/affiche info` | indique l'image de l'affiche regardée |
| `/affiche donner <joueurs> <nombre> <nom ou URL>` | donne des affiches déjà imprimées |
| `/images import "lien"` · `/images liste` · `/images supprimer <image>` | tous les joueurs (voir plus haut) |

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

Les images du site (`site:…`) sont envoyées aux joueurs **par la connexion Minecraft** : les joueurs
n'ont pas besoin d'accéder au port 30089. Ce port ne sert qu'au site d'administration
(il doit être ouvert chez BoxToPlay pour que vous puissiez ouvrir le site dans votre navigateur).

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
