# Mushoku

La magie de *Mushoku Tensei* dans Minecraft **26.3** (Fabric, Java 25).

- **Six races jouables** : Humain, Elfe, Nain, Homme-bête, Migurd, Superd. Chacune a son corps (vie,
  vitesse, taille, force), sa réserve de mana et ses écoles de prédilection. Le choix se fait à la
  première connexion.
- **Le mana** revient seul (deux fois plus vite accroupi ou couché) et **grandit à force d'être vidé**,
  comme l'entraînement de Rudeus enfant. S'épuiser fait tourner la tête.
- **22 sorts du roman**, sur sept écoles (feu, eau, vent, terre, guérison, barrière, purification) et
  sept rangs (débutant → divin) : Boule d'eau, Canon de pierre, Bourbier, Flamme d'exode, Cumulonimbus,
  Foudre, Soin saint…
- **Les incantations se disent au micro** (reconnaissance vocale hors ligne, français et anglais) ou
  se récitent en tenant la touche. Le texte s'affiche à l'écran et s'illumine mot à mot.
- **Le lancer sans incantation (muei)** : à force de lancer un sort, on peut tenter de le lancer
  sans un mot. Chaque essai, réussi ou non, fait progresser l'aptitude, qui sert ensuite pour tous les
  sorts.
- **Créer ses propres sorts** : on écrit une incantation libre ; il suffit qu'elle contienne les bons
  mots-clés (une puissance invoquée, une école, une forme). Le grimoire montre en direct ce que les
  esprits y entendent. Un mot de fusion (« mêle », « unis ») combine deux écoles d'attaque comme le fait
  Rudeus : boue, vapeur, magma, tempête de feu, foudre, tempête de sable.
- **Donjons** : de rares portails anciens ouvrent des labyrinthes de téléportation aléatoires, créés pour le
  groupe puis effacés ; le gardien attend au plus profond.
- **Avec Create (Create Fly)** : le moteur de mana, réglé comme le moteur créatif, tourne au mana du mage qui
  s'y est lié (ou d'une réserve de mana posée contre lui) ; plus il tourne vite, plus il consomme.
- **Des sorts spectaculaires**, d'autant plus que le rang est haut : cercles magiques qui se dessinent
  pendant l'incantation, cercle dans le ciel et tremblement de terre pour les sorts saints, ondes de
  choc, colonnes de feu, tornades, orage qui cherche les monstres.

## Jouer

| Touche | Action |
| --- | --- |
| `K` | Grimoire : préparer un sort, voir sa maîtrise et son incantation, activer la voix, créer un sort |
| `V` (maintenir) | Incanter le sort préparé (au micro si la voix est activée, sinon récitation) |
| `G` | Lancer sans incantation |
| `[` / `]` | Sort précédent / suivant |
| `H` | Pilier de terre sous ses pieds (terre maîtrisée) |
| `Espace` ×2 | S'envoler, porté par le vent (vent avancé maîtrisé, consomme du mana) |

Pour commencer : un **manuel de magie** (livre + lapis-lazuli + éclat d'améthyste, ou dans les temples
des villages) enseigne les cinq sorts débutants. Les **parchemins** se trouvent dans les coffres des
donjons, temples, bibliothèques des forts et manoirs. Un sort d'un rang demande d'avoir maîtrisé (50)
un sort du rang précédent de la même école.

**La maîtrise sert aussi hors des sorts** : la terre maîtrisée (un sort intermédiaire à 50) dresse un
pilier qui soulève le mage, plus haut aux rangs supérieurs ; le vent maîtrisé amortit toutes les chutes ;
au rang avancé, il porte le mage dans les airs tant que son mana tient (le mana ne revient pas en vol).

Les **bâtons** (apprenti, mage, saint) et la **baguette** renforcent les sorts et en réduisent le coût.

### Compagnons et Hearthborn

Accroupi, clic droit sur un compagnon (Paul, Roxy, Ghislaine, Ruijerd, Eris, Sylphie, Aisha) : il vous
suit. Le **lien** avec lui (0 à 100) grandit en voyageant côte à côte (un point par minute) et en
combattant ensemble (deux points par ennemi vaincu) ; il s'affiche quand on lui dit d'attendre ou de suivre.

Avec [Hearthborn](https://github.com/Ajustor/Hearthborn) 0.2 ou plus (facultatif), les compagnons
adultes (pas Aisha ni Norn) acceptent, avec les objets de Hearthborn, de fréquenter celui qui les a
recrutés à 30 de lien, de se fiancer à 60, de se marier et d'avoir un enfant à 80. Ils gardent leur
apparence du roman ; leur race et leurs couleurs sont fixées dans leur génome, pour que leurs enfants
leur ressemblent (un enfant de Roxy et d'un humain est à moitié migurd).

### La voix

Dans le grimoire, « Voix : activée » télécharge une fois le petit modèle [Vosk](https://alphacephei.com/vosk)
de la langue du jeu (~40 Mo, dans `.minecraft/mushoku/voice/`). La reconnaissance se fait entièrement
sur l'ordinateur ; le micro n'est ouvert que pendant que la touche d'incantation est tenue. Réglages
(langue du mod, micro, vitesse de récitation, secousses) : bouton ⚙ du grimoire, ou Mod Menu ; ils
sont enregistrés dans `config/mushoku-client.json`. La langue du mod peut différer de celle du jeu.

### Commandes (opérateurs)

```
/mushoku race <joueurs> <race>
/mushoku mana <joueurs> fill | max <valeur>
/mushoku learn <joueurs> <sort|all>
/mushoku mastery <joueurs> <sort|all> <0-100>
/mushoku reset <joueurs>
```

## Développer

```
./gradlew build        # compile, tests unitaires, jar dans build/libs
./gradlew runClient    # le jeu avec le mod
python tools/textures.py   # régénère les textures provisoires des objets
```

Le projet suit la structure de `minecities` : sources communes dans `src/main`, client dans
`src/client` (Fabric Loom, environnements séparés). Gradle doit tourner sous Java 25
(`gradle/gradle-daemon-jvm.properties`).

| Paquet | Rôle |
| --- | --- |
| `magic` | sorts, mana, lancer (serveur), effets et visuels, lecture des incantations créées |
| `race` | races et leurs effets sur le corps |
| `client.chant` | l'incantation en cours, le suivi de la voix |
| `client.voice` | micro, Vosk, téléchargement des modèles |
| `client.screen`, `client.hud` | grimoire, création, choix de race, HUD, secousses |

Le serveur vérifie tout : un sort doit être connu, le mana suffisant, le sort prêt, et une incantation
doit avoir duré au moins la moitié de sa durée normale.

### CI (`.github/`)

- `build` (pull requests, push sur `main`) : compilation et tests unitaires.
- `gametest` (pull requests qui touchent `src/`, ou à la demande) : les scènes en jeu sous un écran
  virtuel.
- `release` (tag `vX.Y.Z`, égal à `mod_version` sans `-dev`) : release GitHub avec le jar.
- `contributors` : chaque commit doit être d'Ajustor (auteur et committer), sans co-auteur.
- Hearthborn n'étant pas sur un Maven public, la CI le publie dans son Maven local depuis son dépôt, au tag
  qui correspond à `hearthborn_version` (`.github/actions/hearthborn`).

Voir [ROADMAP.md](ROADMAP.md) pour la suite.
