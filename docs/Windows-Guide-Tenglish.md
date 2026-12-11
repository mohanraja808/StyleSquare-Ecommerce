# StyleSquare ni Windows laptop lo ela run cheyali

StyleSquare oka fashion shopping application. Customer account create cheskoni products browse cheyochu, wishlist ki save cheyochu, bag lo items add chesi order place cheyochu. Admin catalog, stock, coupons, orders, reviews, sales dashboard manage cheyochu.

## 1. Ee tools lo edi kavalo decide cheyi

| Setup | Install cheyalsina tools |
| --- | --- |
| Docker setup | Docker Desktop, WSL 2 backend support, browser, PowerShell. Docker Compose Docker Desktop thone vastundi. |
| Manual setup | Java **JDK 21**, Apache Maven **3.9+**, Node.js **22** with npm, MySQL Server **8.0**, browser, PowerShell. |
| Code chadavadam or edit cheyadam | IntelliJ IDEA leda VS Code optional. MySQL Workbench optional. |
| API testing | Swagger browser lone open avtundi. Postman optional. Automated API smoke test ki Python 3 kavali. |

Docker method lo Java, Maven, Node, MySQL separate ga install cheyalsina avasaram ledu. Docker containers ee tools ni manage chestayi. First build ki internet kavali. Windows lo WSL 2 backend tho Docker Desktop install cheyi, virtualization support enable undali. [Docker Desktop Windows installation](https://docs.docker.com/desktop/setup/install/windows-install/)

## 2. Docker setup · easiest way

### Step 1 · ZIP extract cheyi

`StyleSquare.zip` ni extract chesi, lopala unna `StyleSquare` folder open cheyi. Correct directory lo `compose.yml`, `backend`, `frontend` kanipistayi. Aa folder lo PowerShell open cheyi.

### Step 2 · Docker Desktop start cheyi

Docker Desktop open chesi engine ready ayye varaku wait cheyi. PowerShell lo ee rendu commands run cheyi.

```powershell
docker version
docker compose version
```

`docker version` lo **Client** and **Server** rendu kanipinchali. Server missing aithe Docker Desktop status check chesi Linux containers engine start cheyi.

### Step 3 · Mee own passwords setup cheyi

```powershell
Copy-Item .env.example .env
notepad .env
```

`.env` file lo equals sign tarvata ee values fill chesi save cheyi.

| Field | Value enti |
| --- | --- |
| `MYSQL_PASSWORD` | Application database user ki strong password |
| `MYSQL_ROOT_PASSWORD` | MySQL root ki vere strong password |
| `JWT_SECRET` | Signing kosam at least 32 bytes random secret. Kinda command output ni use cheyochu. |
| `ADMIN_EMAIL` | Demo admin email. Example `admin@stylesquare.test`. |
| `ADMIN_PASSWORD` | Admin sign-in kosam strong password, minimum 12 characters. |

Random value kavali ante ee command run cheyi. Prathi secret ki fresh output generate chesko.

```powershell
[guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
```

Demo kosam `SHOP_SANDBOX_PAYMENTS=true` and `SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/demo` alane unchu. `.env` lo secrets untayi kabatti aa file ni GitHub ki push cheyaku, inkokariki forward cheyaku.

### Step 4 · Full stack start cheyi

```powershell
docker compose --profile mail config --quiet
docker compose --profile mail up --build -d --wait
docker compose ps
```

Docker first sari images and dependencies download chestundi. MySQL start ayyaka Spring Boot migrations apply chesi sample products seed chestundi. Frontend build Nginx dwaara serve avtundi. `docker compose ps` lo `db`, `backend`, `storefront` healthy ga undali.

| Browser lo open cheyalsindi | URL |
| --- | --- |
| Shopping site | [http://localhost:8080](http://localhost:8080) |
| Spring Boot health check | [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health) |
| API testing | [Swagger UI](http://localhost:8080/swagger-ui/index.html) |
| Demo reset emails | [Mailpit](http://localhost:8025) |

### Step 5 · Customer and admin flows try cheyi

1. Storefront lo **Profile → Create an account** click chesi customer account register cheyi. At least 10 characters unna password pettu.
2. Search lo **Oxford** type cheyi. Everyday Oxford open chesi colour and size select cheyi. Wishlist icon try chesi **Add to bag** click cheyi.
3. Bag lo `FIRSTLOOK` coupon apply cheyi. Subtotal ₹999 leda ekkuva unte demo discount vastundi, maximum discount ₹500.
4. **Continue to checkout** click chesi delivery address add cheyi. **Cash on delivery** leda **Simulated payment** choose chesi order place cheyi. Simulated payment lo **Complete test payment** click cheyi. Dabbu debit avvadu.
5. **Profile → Order history** nundi order open chesi status, address, timeline chudu.
6. Admin test kosam customer account sign out chesi, `.env` lo set chesina admin email/password tho sign in cheyi. **Profile → Store administration** open cheyi. Orders tab lo status ni `CONFIRMED` nundi `DELIVERED` varaku steps lo update cheyochu.
7. Password recovery try cheyalante sign out chesi **Forgot password?** lo customer email enter cheyi. Mailpit lo email open chesi reset link click cheyi.

### Step 6 · Stop, restart, and troubleshoot

```powershell
docker compose --profile mail down
docker compose --profile mail up -d --wait
```

Normal `down` cheste database volume lo customer data, products, orders untayi. Terminal close chesina background containers run avuthayi. Full stack stop cheyalante `down` run cheyi.

```powershell
docker compose logs --tail 100 backend db storefront
```

- **Cannot connect to Docker** ante Docker Desktop open chesi `docker version` lo Server section malli check cheyi.
- **Port 8080 already in use** ante `.env` lo `WEB_PORT=8085` and `STOREFRONT_URL=http://localhost:8085` petti stack ni malli start cheyi. Browser lo `http://localhost:8085` open cheyi.
- **Admin login fail aithe** fresh database boot appudu set chesina email/password check cheyi. Existing user password ni `ADMIN_PASSWORD` marchadam reset cheyadu.
- **Empty catalog** aithe `.env` lo demo Flyway location unda check cheyi. Backend logs lo migration error kanipiste aa error text ni note chesko.
- **Razorpay local checkout lo kanipinchakapothe** demo ki **Simulated payment** use cheyi. Actual Razorpay test mode ki test key, secret, webhook secret and HTTPS webhook configuration kavali.

## 3. Manual setup · Docker lekunda

Windows PowerShell kosam ee instructions. MySQL install chesetappudu root password set chesko. Commands gurthinchela JDK, Maven, Node and MySQL bin folders PATH lo undali. Official downloads ikkada unnayi. [Java 21](https://learn.microsoft.com/en-us/java/openjdk/download), [Maven](https://maven.apache.org/download.cgi), [Node.js 22](https://nodejs.org/en/download), [MySQL Windows setup](https://dev.mysql.com/doc/refman/8.0/en/windows-installation.html)

### Step 1 · Versions check cheyi

```powershell
java -version
mvn -version
node -v
npm.cmd -v
mysql --version
```

`mvn -version` lo Java 21 kanipinchali. Java 8 kanipiste `JAVA_HOME` ni JDK 21 folder ki set chesi terminal reopen cheyi.

### Step 2 · MySQL database and app user create cheyi

MySQL start chesi `mysql -u root -p` run cheyi. Kinda SQL lo `REPLACE_WITH_RANDOM_PASSWORD` place lo own password pettu. Ee query project files lo hardcode cheyaku.

```sql
CREATE DATABASE stylesquare CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'stylesquare'@'127.0.0.1' IDENTIFIED BY 'REPLACE_WITH_RANDOM_PASSWORD';
GRANT ALL ON stylesquare.* TO 'stylesquare'@'127.0.0.1';
```

### Step 3 · Backend start cheyi

Project folder lo PowerShell open chesi run cheyi. Prompt vacchinappudu database password and demo admin password enter cheyi.

```powershell
$env:DB_URL = 'jdbc:mysql://127.0.0.1:3306/stylesquare'
$env:DB_USER = 'stylesquare'
$env:DB_PASSWORD = Read-Host 'Database password' -MaskInput
$env:JWT_SECRET = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$env:ADMIN_EMAIL = 'admin@stylesquare.test'
$env:ADMIN_PASSWORD = Read-Host 'Admin password, at least 12 characters' -MaskInput
$env:SERVER_PORT = '8081'
$env:STOREFRONT_URL = 'http://127.0.0.1:5173'
$env:SPRING_FLYWAY_LOCATIONS = 'classpath:db/migration,classpath:db/demo'
$env:SHOP_SANDBOX_PAYMENTS = 'true'
mvn -f backend/pom.xml spring-boot:run
```

`-MaskInput` kosam PowerShell 7 vadali. Windows PowerShell 5.1 lo aa option available kakapothe PowerShell 7 install cheyi leda aa rendu commands nundi `-MaskInput` teesesi run cheyi. Backend terminal open ga unchu. Permanent local development kosam `JWT_SECRET` ni secure ga store chesi prathi startup lo ade value set cheyochu.

### Step 4 · Frontend start cheyi

Project folder lo second PowerShell open cheyi.

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

[http://127.0.0.1:5173](http://127.0.0.1:5173) open cheyi. Vite `/api` calls ni `127.0.0.1:8081` lo Spring Boot ki pampistundi. Stop cheyadaniki rendu terminals lo `Ctrl+C` press cheyi. Manual mode lo password reset email test cheyalante SMTP leda Mailpit setup kuda kavali.

## 4. Project nenu ela build chesanu

| Phase | Em chesanu |
| --- | --- |
| Requirements and design | Customer and admin workflows define chesi project ni accounts, catalog, shopping, orders, payments, recommendations modules ga design chesanu. |
| MySQL | Flyway SQL migrations rasanu. Products, sizes/colours, bags, wishlist, orders, payments, roles, reviews ki tables and relationships set chesanu. Demo catalog ni separate migration ga pettanu. |
| Java backend | Spring Boot REST APIs rasanu. Spring Security JWT tho session authorization chestundi. BCrypt passwords ni hash chestundi. Hibernate/JPA product detail ki use chesanu. Filter queries and checkout transactions kosam parameterized SQL use chesanu. |
| Cart and orders | Server stock verify chesi subtotal, coupon discount, delivery recalculate chestundi. Checkout appudu price and address copy order lo save avuthundi. Idempotency key tho same request retry aithe existing order ID return avtundi. |
| Recommendations | Browsing, wishlist, bag, and purchase signals tho rule-based product suggestions build chesanu. Customer history aa customer ke kanipistundi. |
| React frontend | Home, catalog, product details, bag, checkout, profile, order tracking and admin pages create chesanu. React Router screens manage chestundi. Axios backend calls chestundi. |
| Build and deployment | Spring Boot JAR and React production build create chesanu. Nginx frontend serve chestundi and API calls forward chestundi. Dockerfiles and Compose tho same services ni vere computer lo deploy cheyochu. |

### Add to bag click chesthe em jaruguthundi?

1. React selected size and colour ki matching variant ID ni identify chestundi.
2. Axios JWT tho `POST /api/cart/items/{variantId}` request pampistundi.
3. Spring Security user ni verify chestundi. Cart service MySQL lo product active ga unda, enni units unnayo check chestundi.
4. MySQL lo cart update ayyaka backend latest count and total ni return chestundi.
5. React nav lo bag count and checkout total refresh chestundi. User malli login ayina cart MySQL nundi vastundi.

### Code ekkada chudali

| Folder or file | Lopala em untundi |
| --- | --- |
| `frontend/src/pages/` | Customer screens and Admin dashboard |
| `frontend/src/components/` | Product cards, wishlist button, loading and error states |
| `frontend/src/context/Store.jsx` | Current user, bag count, saved products |
| `frontend/src/services/api.js` | JWT tho Axios requests |
| `backend/src/main/java/com/stylesquare/` | Java modules and REST APIs |
| `backend/src/main/resources/db/migration/` | MySQL schema |
| `backend/src/main/resources/db/demo/` | Demo products, inventory and coupon |
| `compose.yml` | MySQL, Spring Boot, Nginx, and optional Mailpit start configuration |
| `scripts/smoke.py` | Registration nundi payment and admin operations varaku automated API checks |

## 5. Verification status

Java 21 build, JUnit/Mockito tests, React production build, and local MySQL API workflow checks pass ayyayi. Local deployment Java, MySQL and Nginx tho run chesanu. Docker Compose configuration validate ayyindi. Ee system lo Docker engine unavailable kabatti local deployment native services tho complete ayyindi. Simulated payment and email reset test chesanu. Razorpay provider test flow run cheyalante mee own Razorpay test credentials kavali.

[Project README](../README.md) · [Postman guide](Postman.md)

