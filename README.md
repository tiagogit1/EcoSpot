# EcoSpot — Gestão Inteligente de Resíduos

App Android nativa em **Java** (Programação de Dispositivos Móveis 2026/27).
Os munícipes veem o ecoponto mais próximo, reportam caixotes cheios e ganham
pontos por reciclar.

## Funcionalidades

| Funcionalidade | Onde está |
|---|---|
| Mapa (Google Maps) com ecopontos por cor, filtros por material e rota a pé | `ui/map` |
| Reporte de ocorrência com fotografia e GPS | `ui/report` |
| Dashboard: pontos, nível e streak | `ui/profile` |
| Validação de presença (botão "Ganhar pontos" só a ≤ 15 m) | `ui/map/MapFragment.java` |
| Autenticação por email ou Google, dados na nuvem | `ui/LoginActivity.java`, `data/repo/PerfilRepository.java` |
| Ecopontos adicionados pela comunidade (toque longo no mapa, a ≤ 100 m) | `data/repo/ComunidadeRepository.java` |
| Scanner de triagem "Onde deito isto?" (opcional) | `ui/scanner` |
| Ranking semanal, mensal e geral (opcional) | `ui/ranking` |
| Pedido de recolha de volumosos (opcional) | `ui/bulky` |

## Área coberta: concelho da Covilhã

A app só guarda e mostra ecopontos **dentro do concelho da Covilhã** (cerca de
400 oficiais). O limite vem do OpenStreetMap (relação 5384331, simplificada a
~30 m) e está em `app/src/main/assets/concelho_covilha.json`.

- Os dados da EGF e do OpenStreetMap são filtrados por esse polígono antes de
  serem guardados (`util/AreaGeografica.java`, com testes).
- O mapa não deixa sair do concelho e mostra o limite a tracejado.
- Ecopontos da comunidade só podem ser adicionados dentro do concelho (a app
  verifica o polígono; as regras do Firestore verificam o retângulo envolvente).

## Tema 4: APIs remotas e processamento assíncrono

A app consome três APIs REST públicas com **Retrofit + OkHttp + Gson**:

| API | Para quê | Ficheiro |
|---|---|---|
| Linha da Reciclagem (Grupo EGF) | ecopontos oficiais (inclui a Resiestrela, que serve a Covilhã) | `data/remote/LinhaDaReciclagemApi.java` |
| Overpass (OpenStreetMap) | completa com máquinas de depósito e zonas fora da EGF | `data/remote/OverpassApi.java` |
| OSRM | percurso a pé até ao ecoponto | `data/remote/OsrmApi.java` |
| Open Food Facts | embalagem de um produto pelo código de barras | `data/remote/OpenFoodFactsApi.java` |

- **Assíncrono em Java:** `ExecutorService` nos ViewModels, resultados por `LiveData`.
- **Tratamento de erros:** tempos de espera, alternância entre servidores espelho
  (`EcopontoRepository.pedirComAlternativas`), mensagens ao utilizador.
- **Cache local:** Room guarda ecopontos e produtos consultados; sem rede a app
  mostra os dados guardados.
- **Indicadores de progresso** em todos os pedidos.
- **Excerto equivalente em Kotlin:** [docs/excerto-kotlin.md](docs/excerto-kotlin.md).

## Sistema de pontos (seguro)

É o servidor que decide os pontos, através das regras do Firestore
([firestore.rules](firestore.rules)); a app só propõe alterações.

| Ação | Pontos | Limite |
|---|---|---|
| Visita a um ecoponto (a ≤ 15 m) | +20 | 1 por ecoponto por dia, 5 por dia |
| Reporte de ocorrência | +10 | 3 por dia com pontos (os seguintes são aceites sem pontos) |
| Abrir a app em dias seguidos | streak +1 | — |

- Os pontos só sobem se, **na mesma operação**, for criado o registo da visita
  ou do reporte. Escrever `pontos: 99999` diretamente é recusado.
- O dia, a semana e o mês vêm do **relógio do servidor** (`request.time`):
  mudar a data do telemóvel não dá pontos nem streak.
- As regras têm **19 testes automáticos** no emulador do Firebase:
  ```bash
  cd testes-regras && npm install
  npx firebase-tools emulators:exec --only firestore --project demo-ecoponto "node --test"
  ```
- Limitação: a distância de 15 m continua a ser medida no telemóvel; uma app
  que falsifique o GPS não é detetável só com regras. Para isso seria preciso
  uma Cloud Function com a Play Integrity API (exige o plano pago do Firebase).

## Configuração (obrigatória antes de correr)

O repositório não contém chaves nem ficheiros de configuração privados. Cada
pessoa cria os seus.

### 1. Firebase

1. Em <https://console.firebase.google.com> cria um projeto.
2. Adiciona uma app Android com o nome de pacote `pt.ubi.ecoponto`.
3. Para o login Google, indica a impressão digital SHA-1 da tua chave de debug:
   ```bash
   ./gradlew signingReport
   ```
4. Em **Authentication > Sign-in method** ativa **Email/Password** e **Google**.
5. Em **Firestore Database** cria a base de dados e cola o conteúdo de
   [firestore.rules](firestore.rules) no separador **Regras**.
6. Descarrega o `google-services.json` (depois de ativar o Google, para incluir
   o cliente OAuth) e coloca-o em `app/google-services.json`.

Em alternativa, com a Firebase CLI e o projeto já criado na consola:

```bash
npx firebase-tools deploy --only firestore --project O_TEU_PROJETO
```


### 2. Google Maps

1. Em <https://console.cloud.google.com> (pode ser o mesmo projeto do Firebase)
   ativa a **Maps SDK for Android** e cria uma chave de API.
2. Restringe a chave a apps Android, com o pacote `pt.ubi.ecoponto` e a
   impressão digital SHA-1 da tua chave de debug (`./gradlew signingReport`).
3. Copia `local.properties.example` para `local.properties` e preenche:
   ```properties
   MAPS_API_KEY=a_tua_chave
   ```

**Como a chave fica fora do repositório:** `local.properties` está no
`.gitignore`. O `app/build.gradle.kts` lê a chave desse ficheiro e injeta-a no
`AndroidManifest.xml` só no momento da compilação (`manifestPlaceholders`), por
isso nenhum ficheiro de código-fonte a contém. Numa app Android a chave acaba
sempre dentro do APK; a proteção real é a restrição do passo 2.

### 3. Correr

Abre a pasta no Android Studio e carrega em **Run**, ou na linha de comandos:

```bash
./gradlew installDebug
```

Para demonstrações, usa a versão otimizada (muito mais fluida que a de depuração):

```bash
./gradlew installRelease
```

Testes unitários (JVM: triagem, nomes, distâncias, pontos…):

```bash
./gradlew testDebugUnitTest
```

Testes de interface (Espresso), com um emulador Android ligado. Correm contra os
emuladores do Firebase (autenticação e Firestore com as regras verdadeiras), por isso
não tocam nos dados reais: registo, email por confirmar, nome público e prazo de 30
dias, freguesia, exportar e apagar conta, denúncia de nomes, modo convidado e triagem.

```bash
npx firebase-tools emulators:exec --only auth,firestore --project ecoponto-pdm "./gradlew connectedDebugAndroidTest"
```

Testes das regras de segurança (Node.js):

```bash
cd testes-regras && npx firebase-tools emulators:exec --only firestore --project demo-ecoponto "node --test"
```

## Como testar no emulador

- **Localização:** nos controlos do emulador (⋮ > Location) define um ponto. Para
  testar o "Ganhar pontos", coloca a localização em cima de um ecoponto do mapa.
- **Scanner:** escreve um código manualmente, por exemplo `5449000000996`.
- **Emulador lento:** dá-lhe pelo menos 4 GB de RAM (Device Manager > editar) e
  usa a versão otimizada (`installRelease`).
- **Sem rede:** ativa o modo de avião depois de carregar o mapa uma vez; os
  ecopontos e os produtos já consultados continuam disponíveis.

## Trabalho futuro: recompensas

Os pontos ainda não se trocam por nada. Ideias para dar-lhes valor real:

- **Comércio local:** parceiros da Covilhã oferecem descontos a partir de um nível
  (ex.: "Guardião" = 5 % num café aderente), validados por um código QR único gerado
  no servidor (Cloud Function), para não poder ser copiado.
- **Tarifa de resíduos:** a Câmara/ADC poderia descontar na fatura da água a quem
  recicla com regularidade (modelo "PAYT – pague consoante o que deita fora").
- **Desafios de bairro:** ranking por freguesia e prémio coletivo (ex.: árvores
  plantadas) para a freguesia com mais visitas a ecopontos no mês.

## Limitações conhecidas

- **Fontes de ecopontos.** O OpenStreetMap tem poucos ecopontos na Covilhã
  (cerca de 25). Por isso a fonte principal são os dados oficiais do localizador
  público da [Linha da Reciclagem](https://linhadareciclagem.pt/pt/ecopontos-e-ecocentros/ecopontos-e-ecocentros/)
  do Grupo EGF (cerca de 270 ecopontos num raio de 6 km da Covilhã e cerca de
  51 000 no país). Esse serviço não é uma API documentada: a app descarrega os
  dados uma vez por semana (≈ 0,9 MB comprimidos), guarda-os no Room e, se o
  serviço mudar, continua com a cache e com o OpenStreetMap. Os munícipes podem
  ainda adicionar ecopontos em falta (Firestore). Os dados pertencem à EGF e são
  usados aqui só para fins académicos, com indicação da fonte em cada ecoponto.

- As fotografias dos reportes são guardadas comprimidas dentro do documento
  Firestore (Base64), porque o Firebase Storage já não está disponível no plano
  gratuito. Para produção deve usar-se Storage.
- Os pontos são atribuídos pela app (cliente). Um sistema real validaria os
  check-ins no servidor (Cloud Functions) para impedir batota.
- Os servidores públicos do Overpass e do OSRM têm limites de utilização e podem
  estar temporariamente indisponíveis; a app tenta servidores alternativos e usa a cache.

## Estrutura

```
app/src/main/java/pt/ubi/ecoponto/
  data/local    Room (cache)
  data/remote   Retrofit (APIs REST)
  data/repo     Repositórios (rede + cache, Firestore)
  data/model    Modelos
  ui/           Activities, Fragments e ViewModels
  util/         Regras de gamificação e de triagem (com testes unitários)
```
