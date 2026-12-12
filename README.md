# EcoSpot

App Android nativa em Java para a gestão de resíduos no concelho da Covilhã, feita para a cadeira de Programação de Dispositivos Móveis da UBI (2026/27).

Os munícipes encontram o ecoponto mais próximo, descobrem em que contentor deitar cada embalagem, reportam problemas com fotografia e pedem a recolha de volumosos. Cada visita a um ecoponto dá pontos, que contam para um ranking por semana, mês e freguesia. A Câmara recebe os pedidos numa área de gestão e responde dentro da app.

A interface está em português de Portugal e em inglês, conforme a língua do telemóvel ou a que se escolher nas Definições.

## Funcionalidades

| Funcionalidade | Onde está |
|---|---|
| Mapa com os ecopontos por cor, filtros por material e rota a pé | `ui/map` |
| "Ganhar pontos" só a menos de 15 m do ecoponto | `ui/map/MapFragment.java` |
| Reporte de um problema com fotografia e GPS | `ui/report` |
| Perfil com pontos, nível e dias seguidos | `ui/profile` |
| Login por email ou Google, e modo convidado só de consulta | `ui/LoginActivity.java` |
| Triagem "Onde deito isto?" pelo código de barras | `ui/scanner` |
| Ranking semanal, mensal e geral, também por freguesia | `ui/ranking` |
| Pedido de recolha de volumosos | `ui/bulky` |
| Ecopontos em falta acrescentados pela comunidade (toque longo no mapa) | `data/repo/ComunidadeRepository.java` |
| Área de gestão da Câmara: ver pedidos, mudar o estado e responder | `ui/gestao` |
| Contactos de quem trata de cada tipo de problema | `ui/common/ContactosCartao.java` |
| Exportar ou apagar os dados da conta (RGPD) | `ui/profile/DefinicoesActivity.java` |
| Escolha da língua (português ou inglês) nas Definições | `util/Lingua.java`, `ui/profile/DefinicoesActivity.java` |
| Avisos quando a Câmara responde | `util/AvisosWorker.java`, `util/AvisosAoVivo.java` |

## APIs remotas e processamento assíncrono

A app usa quatro APIs REST públicas, com Retrofit, OkHttp e Gson:

| API | Para quê | Ficheiro |
|---|---|---|
| Linha da Reciclagem (Grupo EGF) | ecopontos oficiais da Covilhã | `data/remote/LinhaDaReciclagemApi.java` |
| Overpass (OpenStreetMap) | máquinas de depósito, lojas que recebem pilhas e zonas sem dados da EGF | `data/remote/OverpassApi.java` |
| OSRM | percurso a pé até ao ecoponto | `data/remote/OsrmApi.java` |
| Open Food Facts | embalagem de um produto a partir do código de barras | `data/remote/OpenFoodFactsApi.java` |

Os pedidos correm em segundo plano num `ExecutorService` dentro dos ViewModels, e os resultados chegam à interface por `LiveData`. Quando um servidor falha, a app tenta servidores espelho (`EcopontoRepository.pedirComAlternativas`). Os ecopontos e os produtos ficam guardados em Room, por isso a app continua a mostrar o que já carregou quando fica sem rede.

O enunciado pede um excerto noutra linguagem: está em [docs/excerto-kotlin.md](docs/excerto-kotlin.md), com o mesmo pedido em Java e em Kotlin.

## Área coberta

A app só guarda e mostra ecopontos dentro do concelho da Covilhã (cerca de 400 oficiais). O limite vem do OpenStreetMap (relação 5384331, simplificada a cerca de 30 m) e está em `app/src/main/assets/concelho_covilha.json`. O mapa não deixa sair do concelho, e as regras do Firestore recusam visitas e ecopontos novos fora dele.

## Como funcionam os pontos

Quem decide os pontos é o servidor, através das [regras do Firestore](firestore.rules). A app só propõe as alterações.

| Ação | Pontos | Limite |
|---|---|---|
| Visita a um ecoponto, a menos de 15 m | +20 | uma vez por ecoponto e por dia, 5 por dia |
| Reporte, depois de a Câmara o marcar "Resolvido" | +10 | 3 por dia |
| Abrir a app em dias seguidos | +1 dia seguido | conta uma vez por dia |

Os pontos só sobem na mesma operação em que se cria o registo que os justifica, e só em valores fixos: escrever `pontos: 99999` é recusado. O dia, a semana e o mês vêm do relógio do servidor, por isso mudar a data do telemóvel não dá pontos. Os contentores do lixo comum e os ecopontos da comunidade não dão pontos. As regras têm 96 testes automáticos (ver [Testes](#testes)).

## Requisitos

| Ferramenta | Versão |
|---|---|
| Android Studio | Compatível com o Android Gradle Plugin 9.3.0 |
| JDK | 17 (o que vem com o Android Studio) |
| Gradle | 9.9.2 (wrapper incluído: `./gradlew`) |
| Android SDK | `compileSdk` e `targetSdk` 37; mínimo Android 8.0 (API 26) |
| Node.js | 24.15.0, para os testes das regras e os dados de demonstração |
| Firebase CLI | 15.39.0, corrido com `npx firebase-tools`, sem instalação global |

As versões das bibliotecas estão em `app/build.gradle.kts`.

## Configuração

O repositório não tem chaves nem ficheiros de configuração privados. Cada pessoa cria os seus.

### Firebase

1. Na [consola do Firebase](https://console.firebase.google.com) cria um projeto e acrescenta uma app Android com o pacote `pt.ubi.ecoponto`.
2. Para o login com Google, regista a impressão digital SHA-1 do teu computador:
   ```bash
   ./gradlew signingReport
   ```
3. Em Authentication, ativa os fornecedores Email/Password, Google e Anónimo (este último é o do modo convidado).
4. Cria a base de dados do Firestore e publica as regras e os índices:
   ```bash
   npx firebase-tools deploy --only firestore:rules,firestore:indexes --project O_TEU_PROJETO
   ```
5. Descarrega o `google-services.json` depois de ativar o Google e põe-no em `app/google-services.json`.

### Google Maps

1. Na [Google Cloud Console](https://console.cloud.google.com) ativa a Maps SDK for Android e cria uma chave de API.
2. Restringe a chave a apps Android, com o pacote `pt.ubi.ecoponto` e a SHA-1 de cada computador.
3. Copia `local.properties.example` para `local.properties` e preenche:
   ```properties
   MAPS_API_KEY=a_tua_chave
   ```

O `local.properties` está no `.gitignore`. O `app/build.gradle.kts` lê a chave e só a põe no `AndroidManifest.xml` durante a compilação, por isso não aparece em nenhum ficheiro do código. Dentro do APK a chave fica sempre visível, e é a restrição do passo 2 que a protege.

### Correr

Abre a pasta no Android Studio e carrega em Run, ou:

```bash
./gradlew installDebug
```

Para demonstrações, a versão otimizada é bastante mais fluida:

```bash
./gradlew installRelease
```

### Contas da Câmara (gestor)

O papel de gestor não se pede na app. Na consola do Firebase:

1. Em Authentication → Users, copia o UID da conta.
2. Em Firestore, cria um documento na coleção `gestores` com esse UID como id e um campo `nome` (string), por exemplo `Câmara Municipal da Covilhã`.

A conta tem de ser registada (email ou Google). Uma sessão de convidado nunca é tratada como gestor, mesmo que o seu UID esteja na coleção. O acesso à área de gestão aparece no Perfil da próxima vez que este for aberto.

## Acesso para avaliação

O repositório não contém credenciais. São enviados ao docente à parte, por um canal reservado:

- o `google-services.json` e uma chave do Google Maps restrita, para compilar a app ligada ao projeto Firebase do grupo;
- duas contas de teste já verificadas: um munícipe e um gestor da Câmara.

Para avaliar sem credenciais, usa os emuladores do Firebase e os dados de demonstração (ver [Dados de demonstração](#dados-de-demonstração)). As palavras-passe que aparecem no script e nos testes de interface são de contas que só existem nos emuladores locais e não dão acesso a nenhum serviço real.

## Testes

| Testes | Quantos | Comando |
|---|---|---|
| Unitários (JVM) | 102 | `./gradlew testDebugUnitTest` |
| Regras do Firestore (Node.js) | 96 | `cd testes-regras && npm install && npx firebase-tools emulators:exec --only firestore --project demo-ecoponto "node --test"` |
| Interface (Espresso) | 14 | `npx firebase-tools emulators:exec --only auth,firestore --project ecoponto-pdm "./gradlew connectedDebugAndroidTest"` |
| Análise estática (Lint) | 0 erros, 30 avisos | `./gradlew lintDebug` |

Os testes de interface correm contra os emuladores do Firebase e não tocam nos dados reais. Cobrem o registo, o email por confirmar, o nome público e o prazo de 30 dias para o mudar, a freguesia, exportar e apagar a conta, a denúncia de nomes, o modo convidado e a triagem. Não dependem da língua do telemóvel. Antes de os correr, desliga as animações do emulador (Opções de programador).

## Testar no emulador

- Localização: nos controlos do emulador (⋮ > Location), põe o ponto em cima de um ecoponto para experimentar o "Ganhar pontos".
- Triagem: escreve um código à mão, por exemplo `5449000000996`.
- Sem rede: liga o modo de avião depois de abrir o mapa uma vez. Os ecopontos e os produtos já consultados continuam lá.
- Emulador lento: dá-lhe pelo menos 4 GB de RAM e usa `installRelease`.

### Dados de demonstração

Para ver a app com ranking, pontos, reportes e pedidos sem mexer no Firebase real, usa os emuladores do Firebase. Num terminal, liga-os e deixa-os abertos:

```
npx firebase-tools emulators:start --only auth,firestore --project ecoponto-pdm
```

Noutro terminal, cria os dados e instala a app ligada aos emuladores:

```
node testes-regras/dados-demo.mjs
./gradlew installDebug -PemuladorFirebase=true
```

O script cria oito munícipes com pontos em várias freguesias, uma conta da Câmara, seis reportes e três pedidos de recolha. Entra com `ana@ecospot.test` (munícipe) ou `camara@ecospot.test` (gestor); a palavra-passe está no início do script. Os dados apagam-se quando os emuladores fecham, e correr o script outra vez repõe tudo. Para voltar ao Firebase real, instala sem `-PemuladorFirebase=true`.

## Limitações

- O OpenStreetMap tem poucos ecopontos na Covilhã, por isso a fonte principal é o localizador público da [Linha da Reciclagem](https://linhadareciclagem.pt/pt/ecopontos-e-ecocentros/ecopontos-e-ecocentros/). Não é uma API documentada: a app descarrega os dados uma vez por semana, guarda-os em Room e, se o serviço mudar, continua com a cache e com o OpenStreetMap. Os dados pertencem à EGF e são usados com indicação da fonte em cada ecoponto.
- O plano gratuito do Firebase já não inclui o Cloud Storage, por isso as fotografias dos reportes são comprimidas e guardadas em Base64 num documento à parte ([docs/fotografias-base64.md](docs/fotografias-base64.md)).
- Sem Cloud Functions não há notificações push. Com a app aberta os avisos são imediatos; com a app fechada, o WorkManager verifica de 15 em 15 minutos.
- A distância de 15 m é medida no telemóvel, e uma app que falsifique o GPS não se deteta só com regras. Para isso seria preciso uma Cloud Function com a Play Integrity API, que exige o plano pago.
- Os servidores públicos do Overpass e do OSRM têm limites de utilização. Quando falham, a app tenta servidores alternativos e usa a cache.
- A triagem só reconhece produtos que existem no Open Food Facts. Um código que lá não está dá "Produto não encontrado", e a app sugere acrescentá-lo.

## Estrutura

```
app/src/main/java/pt/ubi/ecoponto/
  data/model/   classes de dados
  data/remote/  interfaces Retrofit das APIs
  data/local/   cache em Room
  data/repo/    repositórios: Firestore e APIs, um por área
  ui/           um pacote por ecrã, com os ViewModels
  util/         lógica sem Android (pontos, triagem, rótulos), com testes
firestore.rules         regras de segurança
firestore.indexes.json  índices compostos
testes-regras/          testes das regras
docs/                   excerto em Kotlin, guião e documentação
hosting/                páginas do site (privacidade, mudar a palavra-passe)
```
