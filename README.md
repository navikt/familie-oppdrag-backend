# familie-oppdrag-backend
Generell proxy mot Oppdragsystemet (OS) for familie-ytelsene

Se [docs/oppdrag-og-okonomi.md](docs/oppdrag-og-okonomi.md) for hvordan appen henger sammen med Oppdragssystemet, og [GLOSSARY.md](GLOSSARY.md) for begrepene.

## Bygging
Bygging gjøres med `mvn clean install`. 

## Swagger
Lokalt: http://localhost:8087/swagger-ui/index.html
Preprod: https://familie-oppdrag-backend.intern.dev.nav.no/swagger-ui/index.html

## Oppsett for Mac med Apple Silicon (M1–M5)
IBM MQ-imaget finnes ikke for `arm64` (verken `ibmcom/mq` eller `icr.io/ibm-messaging/mq`), så på Mac med Apple Silicon
må det kjøres med Rosetta 2-emulering. Stegene er like for alle M-prosessorer, og trengs både for testene (`mvn verify`)
og for å kjøre appen lokalt med MQ.

### 1. Installer Rosetta 2
```
softwareupdate --install-rosetta --agree-to-license
```

### 2. Skru på Rosetta i container-miljøet
#### Colima
```
colima start --vm-type=vz --vz-rosetta
```
#### Docker Desktop
![Docker desktop](./src/test/resources/doc/docker-desktop.png)

#### Podman
Fra Podman 5.6 (også 6.x) er Rosetta skrudd av som standard, og for å bruke det kreves macOS 26 (Tahoe).
Legg til følgende i `~/.config/containers/containers.conf`:
```
[machine]
rosetta = true
```
Bare på Podman 5.6–5.8 må du i tillegg kjøre `podman machine ssh "sudo touch /etc/containers/enable-rosetta"`.
Fra 6.0 trengs ikke dette.

Restart maskinen og sjekk at Rosetta er aktiv:
```
podman machine stop && podman machine start
podman machine inspect --format '{{.Rosetta}}'            # skal gi true
podman machine ssh cat /proc/sys/fs/binfmt_misc/rosetta   # skal gi enabled
```
Podman Desktop har samme innstilling (se bildet), men viser «Enabled» også når `rosetta` mangler i `containers.conf`.
Sjekk derfor alltid med kommandoene over.

![Podman](./src/test/resources/doc/podman.png)

### 3. Hent MQ-imaget for amd64
Ellers prøver Testcontainers å hente `arm64`-varianten og feiler med `no image found in manifest list for architecture "arm64"`.
```
docker pull --platform linux/amd64 ibmcom/mq:latest
# eller med Podman:
podman pull --platform linux/amd64 docker.io/ibmcom/mq:latest
```

### 4. Koble Testcontainers til container-miljøet
Docker Desktop fungerer uten ekstra oppsett. For Colima, se
[Testcontainers-dokumentasjonen](https://java.testcontainers.org/supported_docker_environment/#colima).
For Podman, legg dette i `~/.zshrc`:
```
export DOCKER_HOST="unix://$(podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}')"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
export TESTCONTAINERS_RYUK_DISABLED=true
```
Podman legger inn en `/etc/passwd`-linje for brukeren i MQ-imaget, noe Docker ikke gjør. Da får ikke `mqm` tilgang til
kømanageren, og tilkobling som `admin` feiler med `MQRC_NOT_AUTHORIZED (2035)`. Testene og `DevPsqlMqLauncher` håndterer
dette med `medMqmAutoritet()` i `ContainerTest.kt`.

### 5. Kjør testene
```
mvn verify
```
Feiler det med `Could not find a valid Docker environment`, sjekk at socketen i `DOCKER_HOST` finnes. Hvis ikke, restart
Podman-maskinen fra en vanlig terminal og åpne en ny terminal.

## Kjøring lokalt
#### Sett environment variabel
```
AZURE_APP_CLIENT_ID=<client id i familie-oppdrag i preprod>
```
### Kjøring der app'en starter containere for postgres og MQ
For å kjøre opp appen lokalt kan en kjøre `DevPsqlMqLauncher`, som har spring-profilen `dev_psql_mq` satt.
Appen vil starte containere for siste versjoner av PostgresSql og IBM MQ.
På Mac med Apple Silicon må stegene i «Oppsett for Mac med Apple Silicon» være gjort først.

Appen tilgjengeliggjøres på `localhost:8087`.

### Kjøring med separate containere for postgres og MQ
For å kjøre opp appen lokalt kan en kjøre `DevLauncher`, som har spring-profilen `dev` satt.
Appen tilgjengeliggjøres på `localhost:8087`.

I tillegg må man kjøre opp en MQ-container med docker:
```
docker run \
  --platform linux/amd64 \
  --env LICENSE=accept \
  --env MQ_QMGR_NAME=QM1 \
  --publish 1414:1414 \
  --publish 9443:9443 \
  --detach \
  ibmcom/mq
```
Med Podman: bruk `podman run` og legg til `--passwd=false`, ellers feiler tilkoblingen med `MQRC_NOT_AUTHORIZED (2035)`.

Og sette opp en database lokalt:
```
docker run --name familie-oppdrag -e POSTGRES_PASSWORD=test -d -p 5432:5432 postgres
docker ps (finn container id)
docker exec -it <container_id> bash
psql -U postgres
CREATE DATABASE "familie-oppdrag";
```

Les mer om postgres på nav [her](https://github.com/navikt/utvikling/blob/master/PostgreSQL.md). For å hente credentials manuelt, se [her](https://github.com/navikt/utvikling/blob/master/Vault.md). 

## Simulering mot Oppdrag (via familie-ws-proxy)

Appen kjører i GCP, mens Oppdrag (CICS) og STS kun er tilgjengelig on-premise (FSS).
Begge kall rutes derfor via [familie-ws-proxy](https://github.com/navikt/familie-ws-proxy):

| Kall                        | URL                                                                  |
|-----------------------------|----------------------------------------------------------------------|
| SAML-token for systembruker | `SECURITYTOKENSERVICE_URL` → `.../sts/SecurityTokenServiceProvider/` |
| `simulerBeregning`          | `OPPDRAG_SERVICE_URL` → `.../cics/...`                               |

Proxyen krever et Entra ID-token i `X-Proxy-Authorization`. Tokenet hentes
maskin-til-maskin via Texas (`EntraIDClient`) med target `WS_PROXY_SCOPE`, og
settes på begge kall av `WsProxyAuthorizationOutInterceptor`.

Merk at stien under `/cics/` er ulik i preprod og prod, fordi basen er
`cics-q1.adeo.no` i preprod og `wasapp.adeo.no` i prod.

Lokalt (profilene `dev` og `dev_psql_mq`) brukes `SimuleringSenderMock`, så
verken proxy eller Oppdrag kontaktes.

## Teste i preprod, f.eks Postman eller swagger
I q2 er det mulig å hente ut azure test tokens fra azure-token-generator:
client credential: https://azure-token-generator.intern.dev.nav.no/api/m2m?aud=dev-gcp.teamfamilie.familie-oppdrag-backend
on-behalf-of: https://azure-token-generator.intern.dev.nav.no/api/obo?aud=dev-gcp.teamfamilie.familie-oppdrag-backend


### Test med Postman
For å teste i postman kan du prøve med følgende verdier:

* Http-metode: `POST`<br/>
* Url: `https://familie-oppdrag.nais.preprod.local/api/status`<br/>
* Headers:
  * Authorization: `Bearer <access_token>`
  * Content-Type: `application/json`
* Body: `{ "fagsystem": "A","personIdent": "B","behandlingsId": "1"}`

Du bør få et 404-svar som ser slik ut:
```
{
    "data": null,
    "status": "FEILET",
    "melding": "Fant ikke oppdrag med id OppdragId(fagsystem=A, behandlingsId=1)",
    "stacktrace": null
}
```

## Tilgang til databasene i prod og preprod

Se https://github.com/navikt/familie/blob/master/doc/utvikling/gcp/gcp_kikke_i_databasen.md

## Kontaktinfo
For NAV-interne kan henvendelser om appen rettes til #team-familie på slack. Ellers kan man opprette et issue her på github.

### Kode generert av GitHub Copilot
Dette repoet bruker GitHub Copilot til å generere kode.
