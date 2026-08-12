# Rapport de projet — Application de gestion de Dahira

**Auteur :** Mouhammad Ndour
**Module :** Génie Logiciel — L3
**Période :** 29/07/2026 → 10/08/2026

---

## 1. Introduction et choix du sujet

Le sujet retenu pour les trois projets est la **gestion d'un dahira** (association religieuse). Ce domaine offre un modèle de données simple mais suffisamment riche pour illustrer les concepts attendus (relations `@OneToMany`/`@ManyToOne` et `@ManyToMany`), tout en restant réalisable dans le temps imparti.

Le même modèle métier est décliné dans les trois projets (JEE, Spring MVC, Spring Boot REST), afin de comparer concrètement les trois approches sur un même cas d'usage.

### Modèle de données commun

- **Membre** : id, nom, prénom, téléphone, date d'adhésion
- **Cotisation** : id, montant, date, indicateur de retard — liée à un Membre (`@ManyToOne`)
- **Evenement** : id, titre, date, lieu — lié aux Membres par une relation `@ManyToMany` (table de jointure `membre_evenement`)
- **LogAudit** *(Projet 1 uniquement)* : id, message, date/heure — entité technique d'audit, indépendante du modèle métier

---

## 2. Projet 1 — JEE / CDI / EJB / Hibernate

### 2.1 Architecture et choix techniques

**Environnement :**
- Serveur d'application : WildFly 31.0.1.Final (Jakarta EE 10, namespace `jakarta.*`)
- JDK 21
- Base de données : PostgreSQL 18
- Build : Maven, packaging `war`

**Structure de packages** (racine `sn.dahira`) :
```
sn.dahira.entity      → entités JPA
sn.dahira.dao         → accès aux données (EntityManager, JPQL)
sn.dahira.ejb         → logique métier (EJB, exceptions liées, CDI qualifier/intercepteur)
sn.dahira.exception   → exceptions métier personnalisées
sn.dahira.web         → couche présentation (Servlets)
```
Choix assumé : pas de package `cdi` séparé — le qualificateur/intercepteur reste proche des EJB qu'il concerne, pour limiter la complexité sur un projet de cette taille.

**Dépendances principales (`pom.xml`) :**
- API Jakarta EE déclarées séparément (JPA, EJB, CDI, Servlet) en scope `provided`, plutôt qu'un bundle complet — choix pédagogique pour expliciter les specs réellement utilisées.
- Driver PostgreSQL (`postgresql:42.7.2`), scope par défaut (embarqué dans le `.war`, WildFly ne le fournit pas nativement).
- Lombok (`@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor`) — volontairement pas de `@Data` sur les entités JPA, pour éviter les problèmes de `equals()`/`hashCode()` générés sur les relations (risque de boucles infinies ou de chargements en cascade indésirés).
- JSTL : API + implémentation (`org.glassfish.web:jakarta.servlet.jsp.jstl`) — l'API seule ne suffit pas à l'exécution des balises.

**Persistance — choix JTA vs RESOURCE_LOCAL :**
Deux approches ont été envisagées pour la connexion à PostgreSQL :
- *RESOURCE_LOCAL* (connexion directe dans `persistence.xml`) : plus rapide à mettre en place, mais transactions gérées manuellement dans le code, ce qui s'éloigne de l'esprit conteneur propre à JEE.
- *JTA* (datasource géré par WildFly, référencé par JNDI) : approche standard, transactions gérées automatiquement par le conteneur — cohérente avec l'utilisation des EJB `@Stateless` et du bonus `@TransactionAttribute`.

**Choix retenu : JTA**, pour rester fidèle à l'esprit du module (JEE/EJB), malgré une configuration serveur plus longue à mettre en place (déploiement du driver JDBC comme ressource WildFly + création du datasource `DahiraDS` via la console d'administration, JNDI `java:/DahiraDS`).

### 2.2 Modélisation et relations JPA

- `Cotisation` porte la clé étrangère vers `Membre` (`@ManyToOne` + `@JoinColumn(nullable = false)`) : une cotisation ne peut exister sans son membre.
- `Membre` est le côté **propriétaire** de la relation `@ManyToMany` avec `Evenement` (porte le `@JoinTable`) ; `Evenement` est le côté inverse (`mappedBy`). Un événement peut exister sans participant, ce qui justifie l'absence de contrainte obligatoire sur cette relation.
- Génération des clés primaires en `IDENTITY` (délégué à PostgreSQL), cohérent avec un projet mono-SGBD.
- `hibernate.hbm2ddl.auto = update` : adapté à la phase de développement (le schéma évolue avec les entités sans perte de données), avec la limite assumée qu'en production on privilégierait `validate` + un outil de migration (Flyway/Liquibase).

### 2.3 Couche DAO et requêtes JPQL personnalisées

Un DAO par entité (`MembreDao`, `CotisationDao`, `EvenementDao`, `LogAuditDao`), CRUD complet (`save`, `findAll`, `findById`, `update`, `deleteById`), avec deux requêtes JPQL personnalisées démontrant des besoins métier réels :
- `CotisationDao.getTotalCotisations(membreId)` : agrégation `SUM(c.montant)`, avec gestion explicite du cas `null` (aucune cotisation → retour de `BigDecimal.ZERO` plutôt que `null`, pour rester cohérent sémantiquement).
- `MembreDao.estInscrit(membreId, evenementId)` : requête `JOIN` + `COUNT` sur la relation `@ManyToMany`, préférée à un chargement complet de la collection en mémoire suivi d'un `.contains()` (plus coûteux si la collection est grande).

**Point technique important** : les méthodes DAO qui modifient la base (`save`, `update`, `deleteById`) sont annotées `@Transactional` (CDI). Sans cette annotation, une `TransactionRequiredException` est levée par WildFly — un bean CDI simple (`@ApplicationScoped`) ne bénéficie pas automatiquement de la gestion transactionnelle propre aux EJB `@Stateless`.

### 2.4 Couche EJB — logique métier

Deux EJB `@Stateless` :

- **`MembreService.inscrireMembreAEvenement(membreId, evenementId)`** : vérifie l'existence du membre et de l'événement, puis l'absence d'inscription préalable, avant de manipuler la collection `@ManyToMany` côté propriétaire. Grâce au *dirty checking* d'Hibernate (l'entité `Membre` reste managée dans la même transaction), aucun appel explicite à `update()` n'est nécessaire.
- **`CotisationService.enregistrerCotisation(membreId, montant, date)`** : applique deux règles métier — montant minimum de 1000 FCFA (le montant fixe est un plancher, pas un plafond) et détection automatique du retard (cotisation enregistrée après le 10 du mois → `enRetard = true`, sans bloquer l'enregistrement).

### 2.5 Exceptions métier

Deux exceptions *checked* (`extends Exception`), annotées `@ApplicationException(rollback = true)` :
- `EntiteIntrouvableException` : membre ou événement inexistant.
- `MembreDejaInscritException` : tentative de double inscription à un même événement.

Choix de deux exceptions distinctes plutôt qu'une exception générique, pour permettre à la couche présentation de réagir différemment selon le cas (message utilisateur adapté), via un `catch` multi-type (`catch (EntiteIntrouvableException | MembreDejaInscritException e)`).

### 2.6 CDI — Intercepteur

Un intercepteur `@Loggable` / `LoggingInterceptor` (`@AroundInvoke`) enregistre le nom de la méthode appelée et son temps d'exécution, autour de `context.proceed()` protégé par un bloc `try/finally` (garantit que la mesure de durée s'exécute même si la méthode interceptée lève une exception).

### 2.7 Bonus — `@TransactionAttribute`

Pour démontrer concrètement l'intérêt de `TransactionAttributeType.REQUIRES_NEW`, un `AuditService` a été ajouté : chaque appel intercepté par `@Loggable` déclenche l'enregistrement d'un `LogAudit` en base, **dans une transaction indépendante** de la transaction métier en cours.

Vérification effectuée : lors d'une tentative d'inscription en échec (membre déjà inscrit → rollback de la transaction de `inscrireMembreAEvenement`), le `LogAudit` correspondant reste bien présent en base — preuve que `REQUIRES_NEW` isole correctement les deux transactions.

### 2.8 Couche présentation — Servlets/JSP

Choix de **Servlets/JSP** plutôt que JSF, pour deux raisons : le sujet laisse le choix libre, et cette approche prépare mieux la compréhension de Spring MVC (Projet 2), dont les mécanismes automatisent ce qu'on implémente ici manuellement (dispatching, modèle, vue).

Pages fonctionnelles réalisées (au-delà du minimum de 3 exigé) :
- Membres : liste, ajout, détail/modification (avec affichage du total des cotisations, réutilisant `getTotalCotisations`)
- Cotisations : ajout (formulaire avec sélection du membre)
- Événements : liste, ajout, inscription d'un membre

**Pattern Post-Redirect-Get (PRG)** appliqué systématiquement après un `POST` réussi (`sendRedirect` plutôt que `forward`), pour éviter la double soumission de formulaire lors d'un rafraîchissement de page (F5).

Validation des données effectuée côté serveur (jamais uniquement côté client/HTML5), avec réaffichage du formulaire et message d'erreur en cas d'échec.

### 2.9 Difficultés rencontrées et solutions

- **Conflit de drivers JDBC dans WildFly** : deux versions du driver PostgreSQL déployées simultanément ont provoqué des erreurs de dépendances en cascade (`WFLYCTL0441`) lors de la suppression de l'une d'elles, cassant plusieurs datasources existants sur le serveur. Résolution : suppression complète des datasources et redéploiement propre avec un seul driver.
- **`TransactionRequiredException`** sur les opérations d'écriture des DAO : cause identifiée (bean CDI simple, pas de gestion transactionnelle automatique contrairement à un EJB) ; résolue par l'ajout de `@Transactional` sur les méthodes concernées.
- **Résolution des balises JSTL** : l'ajout de l'API seule (`jakarta.servlet.jsp.jstl-api`) sans son implémentation empêchait la compilation/l'exécution des balises `<c:forEach>`/`<c:out>` — corrigé par l'ajout de la dépendance d'implémentation correspondante.

### 2.10 Récapitulatif de conformité au sujet

| Exigence | Statut |
|---|---|
| ≥2 entités liées, `@OneToMany`/`@ManyToOne` | ✅ Membre / Cotisation |
| `@ManyToMany` | ✅ Membre / Evenement |
| `persistence.xml`, entités JPA | ✅ |
| DAO + requête JPQL personnalisée | ✅ `SUM`, `JOIN` + `COUNT` |
| ≥2 EJB `@Stateless`, méthode métier non triviale | ✅ MembreService, CotisationService |
| Exception métier `@ApplicationException` | ✅ 2 exceptions distinctes |
| CDI `@Inject` + Qualifier/Intercepteur | ✅ Intercepteur `@Loggable` |
| ≥3 pages fonctionnelles (liste/ajout/détail-modif) | ✅ Dépassé (7 pages) |
| Bonus `@TransactionAttribute` | ✅ `REQUIRES_NEW` démontré (AuditService) |
| Bonus sécurité par rôles | Non traité (hors périmètre retenu) |

---

## 3. Projet 2 — Spring MVC Core (sans Spring Boot)

### 3.1 Architecture et choix techniques

**Environnement :**
- Conteneur de Servlets : Apache Tomcat 10.1.54 (Jakarta EE 10, namespace `jakarta.*` — cohérent avec Projet 1)
- JDK 21, PostgreSQL 18 (même base `dahira_db` que Projet 1, le modèle de données étant strictement identique)
- Build : Maven, packaging `war`

**Choix du serveur — Tomcat plutôt que WildFly :** ce projet n'utilise ni EJB ni CDI, uniquement le conteneur d'injection de dépendances propre à Spring. Un serveur JEE complet (WildFly) aurait été surdimensionné ; Tomcat, simple conteneur de Servlets, est le choix cohérent. Point de vigilance documenté : Tomcat 9 (déjà installé par ailleurs) utilise encore le namespace `javax.*` (Java EE 8) ; Tomcat 10+ a été retenu pour rester aligné sur `jakarta.*`.

**Configuration 100 % Java, sans `web.xml` :** conformément à l'esprit du sujet et en préparation de Projet 3 (entièrement basé sur la configuration Java), le projet n'utilise aucun fichier XML de configuration. Deux classes assument cette responsabilité :
- `WebAppInitializer` (implémente `WebApplicationInitializer`) : détectée automatiquement par Tomcat au démarrage (mécanisme `ServletContainerInitializer`), elle enregistre le `DispatcherServlet` et le mappe sur `/`.
- `WebConfig` (`@Configuration @EnableWebMvc @ComponentScan`) : active l'infrastructure Spring MVC, scanne les `@Controller`, configure le résolveur de vues JSP (`/WEB-INF/views/`).

**Différence fondamentale avec Projet 1** : en JEE, chaque Servlet possédait sa propre URL (`@WebServlet("/membres")`). Ici, un seul `DispatcherServlet` capte toutes les requêtes et les redistribue en interne vers la méthode `@Controller` correspondant à l'URL, via `@RequestMapping`/`@GetMapping`/`@PostMapping`.

### 3.2 Persistance — JPA/Hibernate configuré manuellement (sans Spring Data JPA)

Choix assumé de **ne pas utiliser Spring Data JPA** dans ce projet, alors même que le sujet l'autorise, dans un objectif pédagogique explicite : comprendre ce que Spring Data JPA automatisera en Projet 3 avant de l'utiliser. Deux classes de configuration remplacent le `persistence.xml`/datasource JNDI de Projet 1 :

- `DataSourceConfig` (`@Bean DataSource`) : connexion PostgreSQL construite via `DriverManagerDataSource` (sans pool de connexions — limite assumée, `HikariDataSource` serait le choix de production).
- `JpaConfig` (`@Bean LocalContainerEntityManagerFactoryBean`, `@Bean JpaTransactionManager`, `@EnableTransactionManagement`) : construit l'`EntityManagerFactory` à partir du `DataSource`, scanne les entités (`sn.dahira.entity`), active Hibernate comme fournisseur JPA.

Les trois entités (`Membre`, `Cotisation`, `Evenement`) sont réutilisées à l'identique depuis Projet 1, sans aucune modification — aucune dépendance à CDI/EJB n'y figurait.

**DAO** : structure identique à Projet 1 (`@Repository` au lieu de `@ApplicationScoped`, `@PersistenceContext` pour l'injection de l'`EntityManager`). Point de vigilance documenté : `@Transactional` doit impérativement venir de `org.springframework.transaction.annotation` et non de `jakarta.transaction` — la première est interprétée par le `JpaTransactionManager` configuré, la seconde n'aurait aucun effet dans ce contexte (aucun conteneur JEE ne l'interprète ici).

### 3.3 Couche service — `@Service` et gestion du rollback

`MembreService` et `CotisationService` reprennent la même logique métier qu'en Projet 1 (`@Service` remplace `@Stateless`, `@Autowired` remplace `@Inject`). Différence importante documentée : contrairement à EJB (`@ApplicationException(rollback = true)` forçait le rollback même sur une exception *checked*), **Spring ne fait un rollback automatique que sur les `RuntimeException`, par défaut**. Les deux exceptions métier (`EntiteIntrouvableException`, `MembreDejaInscritException`), restées *checked*, nécessitent donc une déclaration explicite :
```java
@Transactional(rollbackFor = {EntiteIntrouvableException.class, MembreDejaInscritException.class})
```
Sans ce `rollbackFor`, une transaction aurait pu committer partiellement malgré une exception métier levée — perte de l'atomicité pourtant garantie automatiquement en Projet 1.

### 3.4 Validation — DTO, Bean Validation, Mapper

Le sujet exige `@ModelAttribute`, `@Valid` et `BindingResult` — non utilisés en Projet 1. Mise en œuvre :
- Un DTO de formulaire par entité concernée (`MembreForm`, `CotisationForm`, `EvenementForm`), distinct de l'entité JPA — sépare les champs réellement saisissables (formulaire) des champs techniques/calculés de l'entité (`id`, collections, `totalCotisations`). Annotations Bean Validation (Hibernate Validator, implémentation de la spec Jakarta Validation) : `@NotBlank` (texte), `@NotNull` (tout autre type, notamment `LocalDate`/`Long`), `@DecimalMin` (montant de cotisation).
- **Double niveau de validation assumé** pour `CotisationForm` : `@DecimalMin("1000")` protège la couche formulaire, tandis que la vérification manuelle déjà présente dans `CotisationService` (`IllegalArgumentException`) reste en place comme garde métier indépendante de l'appelant (principe *never trust the caller* — un futur appelant non-web, par exemple un endpoint REST en Projet 3, ne passerait pas par le DTO).
- **Mapper** (`MembreMapper`) créé uniquement pour `Membre`, qui nécessite un mapping dans les deux sens (DTO→Entité pour l'ajout, Entité→DTO pour préremplir la modification). Pour `Cotisation` et `Evenement`, où le mapping n'intervient qu'une fois et dans un seul sens, le mapper a été jugé superflu et volontairement omis — évite le code mort et illustre que le pattern DTO/Mapper/Service n'est pas une recette à appliquer mécaniquement.
- Erreur de logique à éviter (rencontrée puis corrigée) : la règle métier `enRetard` avait initialement été dupliquée dans le mapper et dans le service — retirée du mapper pour respecter le principe DRY et éviter un bug silencieux en cas de modification future de la règle à un seul des deux endroits.

Côté vue, la taglib Spring Form (`http://www.springframework.org/tags/form`, préfixe `form`) est utilisée pour les formulaires liés à un `@ModelAttribute` (`<form:input>`, `<form:errors>`, `<form:select>`) — distincte de la taglib JSTL (`jakarta.tags.core`, préfixe `c`) conservée pour l'affichage de listes.

### 3.5 Couche présentation

Un `@Controller` par entité (`MembreController`, `CotisationController`, `EvenementController`), regroupant plusieurs actions (URLs) par classe — contrairement à Projet 1 où chaque action nécessitait une Servlet séparée. Design repris et étendu depuis une évolution graphique de Projet 1 (Bootstrap 5, sidebar, cartes de type back-office), factorisé via `<jsp:include>` (`header.jsp`/`footer.jsp`).

Automatisations concrètes observées par rapport à Projet 1 : `Model` remplace `request.setAttribute`, `@RequestParam` remplace `request.getParameter` avec conversion de type automatique, `return "redirect:/..."` remplace `response.sendRedirect`, aucun `RequestDispatcher.forward` manuel nécessaire.

### 3.6 Bonus — `HandlerInterceptor`

Équivalent Spring MVC de l'intercepteur CDI de Projet 1, avec une différence de portée notable : l'intercepteur CDI ciblait une méthode métier précise (opt-in via `@Loggable`), tandis que `HandlerInterceptor` s'applique par défaut à toute requête HTTP entrante (opt-out, restreint ici via `addPathPatterns`). Implémentation de `preHandle` (horodatage de départ) et `afterCompletion` (calcul de la durée totale) ; `postHandle` volontairement non implémenté, son rôle (modifier le `Model` avant rendu de la vue) ne correspondant à aucun besoin ici.

### 3.7 Difficultés rencontrées et solutions

- **`Cannot resolve symbol 'DriverManagerDataSource'`** : dépendance `spring-jdbc` manquante (seuls `spring-webmvc`/`spring-context` avaient été déclarés) ; `spring-orm` et `hibernate-core` également ajoutés à cette occasion pour l'intégration JPA.
- **`TransactionRequiredException`** sur les écritures DAO : cause identique à Projet 1 en apparence, mais solution Spring différente (`@Transactional` du bon package, cf. 3.2).
- **`IllegalArgumentException: Name for argument of type [...] not specified`** : Maven ne compile pas par défaut avec le flag `-parameters`, empêchant Spring de résoudre les noms de paramètres de méthode par réflexion pour `@RequestParam Long id` (sans nom explicite). Corrigé globalement via `<parameters>true</parameters>` dans la configuration du `maven-compiler-plugin`, plutôt que de nommer explicitement chaque `@RequestParam` (solution locale, plus fragile).
- **Taglib Spring Form introuvable** : URI erronée par analogie avec JSTL (`jakarta.tags.form`, inexistante) ; la taglib Spring Form conserve son URI historique `http://www.springframework.org/tags/form`, non alignée sur la migration `javax`→`jakarta` puisque fournie par Spring et non par la plateforme Jakarta EE.
- **Confusion de projet** lors de l'application du nouveau design (fichiers modifiés dans `dahira-jee` au lieu de `dahira-spring-mvc`) — repérée via le chemin affiché dans l'explorateur de fichiers avant toute perte de travail.

### 3.8 Récapitulatif de conformité au sujet

| Exigence | Statut |
|---|---|
| Configuration manuelle (Java Config, sans Boot) | ✅ `WebApplicationInitializer` + `@Configuration` |
| `DispatcherServlet` configuré à la main | ✅ |
| `@Component`/`@Autowired` | ✅ |
| ≥2 entités liées | ✅ Réutilisées de Projet 1 |
| Persistance Hibernate/Spring Data JPA sans auto-config | ✅ JPA/Hibernate manuel (choix pédagogique, sans Spring Data) |
| `@Controller` (pas `@RestController`) + JSP | ✅ |
| Formulaires `@ModelAttribute`, `@Valid` + `BindingResult` | ✅ |
| Bonus `HandlerInterceptor`/i18n | ✅ `HandlerInterceptor` (préHandle/afterCompletion) |

---

## 4. Projet 3 — Spring Boot + Spring Data JPA + API REST

### 4.1 Choix architectural : API REST pure plutôt que Thymeleaf

Le sujet laissait le choix entre une vue serveur (Thymeleaf) et une API REST pure testée via Postman. L'API REST pure a été retenue pour deux raisons : diversifier les compétences démontrées sur les trois projets (vue serveur x2 en Projet 1/2, API pure ici) et rendre le bonus front (Angular) cohérent — un frontend JavaScript consomme naturellement du JSON, pas du HTML pré-rendu côté serveur.

### 4.2 Architecture et starters Spring Boot

**Génération** : via Spring Initializr (start.spring.io), Maven, Java 21, packaging **Jar** (et non *War*) — Spring Boot embarque Tomcat comme dépendance plutôt que de déployer sur un serveur externe, contrairement à Projet 1/2.

**Starters utilisés**, chacun regroupant ce qui était ajouté dépendance par dépendance en Projet 2 :
- `spring-boot-starter-web` : `spring-webmvc` + Tomcat embarqué + Jackson (sérialisation JSON)
- `spring-boot-starter-data-jpa` : `spring-orm`/`hibernate-core` + Spring Data JPA + pool de connexions HikariCP par défaut (règle la limite assumée en Projet 2 avec `DriverManagerDataSource`)
- `spring-boot-starter-validation` : Hibernate Validator

**`@SpringBootApplication`** : annotation composite (`@Configuration` + `@EnableAutoConfiguration` + `@ComponentScan`) qui remplace à elle seule `WebAppInitializer`/`WebConfig`/`DataSourceConfig`/`JpaConfig` de Projet 2 — l'auto-configuration détecte les dépendances présentes sur le classpath (driver PostgreSQL, starters) et configure automatiquement `DataSource`/`EntityManagerFactory`/`DispatcherServlet`. Seule la connexion à PostgreSQL reste à préciser, dans `application.properties` (`spring.datasource.*`, `spring.jpa.hibernate.ddl-auto=update` — équivalent direct de `hibernate.hbm2ddl.auto` des deux projets précédents), sans écrire aucune classe Java de configuration.

Les trois entités sont réutilisées à l'identique depuis Projet 1/2.

### 4.3 Spring Data JPA — ce que `JpaRepository` automatise

Après avoir écrit deux fois le CRUD à la main (Projet 1 : `EntityManager` brut ; Projet 2 : idem, via Spring), `JpaRepository<Entité, TypeId>` est utilisé ici : une simple interface, sans implémentation écrite, fournit automatiquement `save`, `findAll`, `findById`, `deleteById`, etc.

Différences de comportement notées à l'usage, précisément identifiables grâce à la comparaison avec l'implémentation manuelle des deux projets précédents :
- `findById` retourne `Optional<Entité>` (pas l'entité ou `null` directement) — force une gestion explicite du cas absent, exploitée via `.orElseThrow(() -> new EntiteIntrouvableException(...))`.
- `deleteById` sur un id inexistant lève `EmptyResultDataAccessException`, alors que l'implémentation manuelle (Projet 1/2) ignorait silencieusement ce cas — les contrôleurs vérifient donc explicitement `existsById(id)` avant suppression, pour lever la propre exception métier de l'application plutôt que de laisser remonter une exception technique.

**Requêtes personnalisées, les deux formes exigées par le sujet sont démontrées** :
- Requête **dérivée** : `CotisationRepository.findByMembreIdOrderByDateDesc(Long membreId)` — le nom de méthode seul suffit à générer le JPQL correspondant.
- **`@Query`** explicite : `CotisationRepository.getTotalCotisations` (agrégation `SUM`, trop complexe pour une convention de nommage) et `MembreRepository.estInscrit` (choix assumé de garder un nom métier explicite et lisible — `estInscrit(...)` — plutôt que la forme dérivée équivalente `existsByIdAndEvenements_Id(...)`, techniquement possible mais jugée moins lisible pour un correcteur découvrant le code).
- Requête dérivée additionnelle ajoutée à l'usage : `findByDateBetween(LocalDate debut, LocalDate fin)` (mot-clé `Between`), support d'une fonctionnalité métier ajoutée hors périmètre initial du sujet (cf. 4.6).

### 4.4 Couche service et DTO — API REST : requête et réponse séparées

Les services (`MembreService`, `CotisationService`) reprennent la logique métier des deux projets précédents (`Optional`/`orElseThrow` remplaçant les vérifications `null`, `rollbackFor` conservé pour les mêmes raisons qu'en Projet 2).

**Nouveauté propre à l'API REST** : un DTO de **requête** (`MembreRequest`, reçu en entrée) et un DTO de **réponse** (`MembreResponse`, retourné en sortie) sont désormais nécessaires dans les deux sens, alors qu'un DTO de formulaire suffisait en Projet 2. Raison principale, documentée par la réflexion menée en amont : retourner l'entité JPA brute en JSON exposerait automatiquement tout nouveau champ ajouté à l'entité (risque de fuite de données), sans que ce soit une décision explicite du développeur.

**Risque de cycle infini identifié avant implémentation** : la relation bidirectionnelle `@ManyToMany` (`Membre.evenements` ↔ `Evenement.membres`) provoquerait, si les entités étaient sérialisées directement par Jackson, une boucle infinie (`Membre → Evenement → Membre → ...`) menant à un `StackOverflowError`. Réglé structurellement par le choix des DTO de réponse : ni `MembreResponse` ni `EvenementResponse` n'exposent les collections d'entités liées — `EvenementResponse` expose uniquement `nombreParticipants` (un entier calculé via `.size()`), `CotisationResponse` expose uniquement `membreId` (pas l'objet `Membre` complet).

**Mapper** : appliqué au même critère qu'en Projet 2 (mapping nécessaire dans les deux sens). Avec l'introduction des DTO de réponse, ce critère est désormais rempli pour les trois entités (contrairement à Projet 2 où `Cotisation`/`Evenement` n'en avaient pas besoin) : `MembreMapper`, `CotisationMapper` (uniquement `toResponse`, le service prenant des paramètres primitifs), `EvenementMapper`.

### 4.5 `@RestController` et gestion centralisée des exceptions

**`@RestController`** = `@Controller` + `@ResponseBody` : toute valeur retournée est sérialisée en JSON, sans `ViewResolver`.

**Conventions REST appliquées** :
- `@PathVariable` (identifiant dans l'URL, `/api/membres/{id}`) distingué de `@RequestParam` (paramètre de requête) utilisé en Projet 1/2.
- `@RequestBody` (désérialisation du corps JSON) remplace `@RequestParam`/`@ModelAttribute` (formulaire `x-www-form-urlencoded`).
- Codes HTTP conformes : `200` (lecture), `201 Created` (création, `POST`), `200` sur modification (`PUT`, ressource déjà existante — identifiant obligatoire dans l'URL, à la différence de `POST`), `204 No Content` (suppression), `404`/`400`/`409` pour les cas d'erreur.

**`GlobalExceptionHandler`** (`@RestControllerAdvice`), placé dans `sn.dahira.exception` pour rester proche des exceptions qu'il traite : centralise, en un seul endroit pour l'ensemble des contrôleurs, la traduction exception → réponse HTTP — `EntiteIntrouvableException` → `404`, `MembreDejaInscritException` → `409 Conflict`, `IllegalArgumentException` → `400`, `MethodArgumentNotValidException` → `400` avec le détail des champs en erreur. Sans ce mécanisme, toute exception non gérée aurait produit un `500` générique et trompeur (le comportement par défaut de Spring Boot pour une exception non interceptée), y compris pour des cas métier parfaitement normaux (identifiant inexistant).

Différence de comportement notée avec Projet 2 : sans `BindingResult` déclaré après `@Valid` (choix fait ici, à la différence de Projet 2), un échec de validation **interrompt** l'exécution de la méthode via `MethodArgumentNotValidException`, plutôt que de laisser la méthode se poursuivre pour réafficher un formulaire — cohérent avec une API REST qui n'a pas de vue à réafficher.

### 4.6 Fonctionnalité additionnelle : membres cotisants d'un mois donné

Fonctionnalité ajoutée à l'initiative de l'auteur, hors périmètre strict du sujet, jugée utile pour un cas d'usage réel de dahira (suivi mensuel des cotisations). Implémentation :
- `CotisationRepository.findByDateBetween` (requête dérivée)
- `CotisationService.getMembresAyantCotiseAuMois(YearMonth mois)` : calcule les bornes du mois (`YearMonth.atDay(1)`/`atEndOfMonth()`), filtre les cotisations, puis `.map(Cotisation::getMembre).distinct()` pour dédupliquer les membres ayant cotisé plusieurs fois dans le mois.
- Endpoint exposé dans `MembreController` (`GET /api/membres/cotisants?mois=2026-08`) plutôt que dans `CotisationController` : décision fondée sur la convention REST voulant que l'URL corresponde à la nature de la ressource **retournée** au client (des membres) plutôt qu'à la source interne des données (des cotisations).

### 4.7 Tests — collection Postman

Tous les endpoints ont été testés au fur et à mesure via Postman : cas nominaux (CRUD complet des trois entités) et cas d'erreur explicitement nommés (id inexistant → 404, validation échouée → 400, montant insuffisant → 400, double inscription → 409, suppression d'une ressource déjà supprimée → 404). Une collection Postman (format v2.1, variable `{{baseUrl}}`) regroupant l'ensemble de ces 21 requêtes est fournie en livrable séparé.

### 4.8 Bonus — Frontend Angular

**Choix Angular** (plutôt que React), sur préférence de l'auteur. Projet généré via Angular CLI 21 (`ng new --routing --style=css`), en écartant volontairement le SSR (Server-Side Rendering) : fonctionnalité utile pour le SEO ou la performance perçue d'un site public, sans pertinence pour une interface d'administration interne consommée localement, au prix d'une complexité d'infrastructure non justifiée ici.

**Architecture** : `models/` (interfaces TypeScript, miroir des DTO de réponse Java), `services/` (`HttpClient`, un service par entité, injection par constructeur — choisie plutôt que la fonction `inject()` plus récente, pour la cohérence visuelle avec l'injection par constructeur utilisée dans `JpaConfig` en Projet 2), `components/`/`pages/` (listes et formulaires par entité, syntaxe de contrôle de flux moderne `@for`/`track`).

**CORS** : configuré globalement côté Spring Boot (`CorsConfig implements WebMvcConfigurer`, `addCorsMappings`, restreint à `/api/**` et à l'origine `http://localhost:4200`) — nécessaire car le navigateur bloque par défaut les requêtes cross-origin entre le frontend (port 4200) et l'API (port 8080).

**Couverture fonctionnelle** : liste, ajout et détail pour Membre ; liste et ajout pour Cotisation ; liste, ajout et inscription d'un membre pour Evenement — couvrant l'intégralité des cas d'usage exposés par l'API REST, au-delà d'un simple affichage de lecture seule.

**Difficulté rencontrée et résolue** : après un premier rendu de liste vide malgré une réponse API correcte (vérifiée directement dans l'onglet Network du navigateur), le problème a été isolé à l'absence de rafraîchissement automatique du DOM après réception asynchrone des données — résolu par un appel explicite à `ChangeDetectorRef.detectChanges()` dans le callback `subscribe`, comportement lié à l'évolution récente de la détection de changement dans les versions actuelles d'Angular.

### 4.9 Récapitulatif de conformité au sujet

| Exigence | Statut |
|---|---|
| Spring Boot + Spring Data JPA | ✅ |
| ≥2 entités liées | ✅ Réutilisées |
| Requête personnalisée (`@Query`/dérivée) | ✅ Les deux formes démontrées |
| `@Service` avec logique métier | ✅ |
| Exceptions via `@ControllerAdvice` | ✅ `GlobalExceptionHandler` |
| `@RestController` CRUD complet (GET/POST/PUT/DELETE) | ✅ |
| Validation `@Valid` | ✅ |
| Vue Thymeleaf ou API REST pure + Postman | ✅ API REST pure, collection Postman fournie |
| Bonus front Angular/React (+3) | ✅ Angular, couverture fonctionnelle complète |

---

## 5. Conclusion

Les trois projets, bâtis sur un modèle de données commun (Membre, Cotisation, Evenement), ont permis de traverser l'écosystème Java d'entreprise selon une progression délibérément construite : JEE/CDI/EJB (Projet 1, socle historique du conteneur d'application), Spring MVC configuré manuellement (Projet 2, compréhension explicite de ce que Spring automatise), puis Spring Boot (Projet 3, l'auto-configuration désormais comprise plutôt que subie).

Cette progression a permis de documenter, à chaque étape, des différences concrètes entre écosystèmes plutôt que de les survoler : gestion transactionnelle (JTA/EJB vs `@Transactional` Spring avec ses règles de rollback différentes par défaut), injection de dépendances (CDI vs conteneur Spring), couche de persistance (JPA brut vs Spring Data JPA), et validation (manuelle vs Bean Validation/`@Valid`). Plusieurs incidents techniques rencontrés en cours de route (conflits de drivers JDBC, dépendances manquantes, exceptions au comportement inattendu comme `TransactionRequiredException` ou `MethodArgumentNotValidException`) ont été diagnostiqués et documentés plutôt que simplement contournés, ce qui a renforcé la compréhension des mécanismes sous-jacents à chaque framework.

Le modèle de données, volontairement minimal (trois entités, deux types de relations), s'est révélé suffisant pour couvrir l'ensemble des exigences des trois sujets sans complexité artificielle, tout en laissant la place à des ajouts motivés par un usage réel (détection automatique du retard de cotisation, suivi mensuel des cotisants, audit transactionnel avec `REQUIRES_NEW`) plutôt que par la seule contrainte du barème.

Le bonus frontend Angular, consommant l'API REST du Projet 3, ferme la boucle applicative de bout en bout — de la base de données PostgreSQL jusqu'à une interface utilisateur fonctionnelle — et constitue une démonstration concrète de l'architecture découplée (backend REST stateless / frontend SPA) qui avait motivé, dès le départ, le choix d'une API REST pure plutôt que d'une vue rendue côté serveur pour ce Projet 3.

**Bilan de conformité global** : les exigences obligatoires des trois projets sont intégralement couvertes, ainsi que l'ensemble des bonus proposés par le sujet (transactions `REQUIRES_NEW` en Projet 1, `HandlerInterceptor` en Projet 2, frontend Angular en Projet 3).
