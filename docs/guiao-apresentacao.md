# Guião da apresentação (15–20 min)

**Tema 4: APIs remotas e processamento assíncrono.**

Uma só história do princípio ao fim, para não dispersar: *a Ana recicla, ganha
pontos, reporta um contentor cheio, a Câmara resolve e a Ana recebe o aviso.* O
que não cabe na história fica para as perguntas.

Material: dois telemóveis (ou emuladores). Um com a conta da **munícipe** e o
outro com a conta de **gestor da Câmara**. Os dois com rede, e a localização do
telemóvel da munícipe junto de um ecoponto da Covilhã.

## 1. O problema (1 min)

Na Covilhã, as pessoas não sabem onde fica o ecoponto mais perto nem em que
contentor deitar cada embalagem, e a Câmara não tem uma forma simples de receber
avisos de contentores cheios ou partidos.

## 2. A história, ao vivo (8–9 min)

| Passo | O que se mostra | O que se diz (Tema 4) |
|---|---|---|
| Abrir o mapa | 399 ecopontos oficiais + OpenStreetMap, agrupados e coloridos | Três APIs remotas (EGF, Overpass, OSRM) com Retrofit; os pedidos correm numa thread de fundo e o resultado chega por LiveData; cache local em Room, por isso o mapa abre em 1,3 s e funciona sem rede |
| "Mais próximo" e rota a pé | Rota desenhada no mapa | OSRM, pedido assíncrono; a interface nunca bloqueia |
| Triagem | Ler o código de barras de um pacote de leite | Open Food Facts + regras portuguesas (o pacote vai para o amarelo) |
| Ganhar pontos | Junto ao ecoponto, "Ganhar pontos" | GPS a ≤ 15 m; o **servidor** decide os pontos (regras do Firestore): valor fixo, uma vez por ecoponto e por dia, no máximo 5 por dia |
| Reportar | Foto + GPS + "Contentor cheio" | A fotografia é comprimida em segundo plano e vai para um documento à parte |
| **Câmara** (2.º telemóvel) | Lista de pedidos → abrir o reporte → "Resolvido" + resposta | Ouvintes em tempo real do Firestore |
| De volta à munícipe | Chega a notificação; +10 pontos no perfil | Aviso imediato com a app aberta; WorkManager de 15 em 15 min com a app fechada |
| Ranking | A posição dela, quanto falta para subir | Ordenado e limitado no servidor (índices); a posição é uma contagem `count()` em vez de descarregar a lista |

## 3. Números (2 min)

Os números do protocolo experimental, por exemplo:

- arranque de 7,6 s para 1,3 s;
- ecopontos de 25 (só OpenStreetMap) para 399 (EGF);
- triagem certa em 92 de 100 produtos (era 75);
- ranking: de até 500 leituras por consulta para no máximo 50, mais uma contagem;
- testes: 91 Java, 85 das regras do Firestore e 14 de interface.

## 4. Segurança e privacidade (2 min)

- Os pontos são decididos no servidor: a app só propõe e as regras confirmam.
- RGPD: exportar os dados (JSON) e apagar a conta.
- Modo convidado, nome público moderado e email nunca visível.

## 5. Limitações, ditas antes que perguntem (1–2 min)

| Limitação | Porquê | O que se fez |
|---|---|---|
| O servidor não consegue confirmar o GPS | O Firestore só vê os números que a app envia | A app recusa localizações simuladas; as regras exigem coordenadas dentro do concelho; uma visita por ecoponto e por dia e no máximo 5 por dia limitam o abuso |
| Notificações não são *push* com a app fechada | O plano gratuito não tem Cloud Functions | Imediatas com a app aberta; com a app fechada, de 15 em 15 min (o mínimo do Android) |
| Fotografias em Base64 no Firestore | O Storage exige o plano pago | Reduzidas e comprimidas, num documento à parte; ver `docs/fotografias-base64.md` |

## 6. Código (1–2 min, se houver tempo)

Os repositórios estão divididos por responsabilidade (`PerfilRepository`,
`PontosRepository`, `PedidosRepository`, `RankingRepository`, `RgpdRepository`),
todos sobre uma base comum (`RepositorioNuvem`). Mostrar o excerto em Kotlin
(`docs/excerto-kotlin.md`) ao lado do mesmo código em Java.

## Perguntas prováveis

- **"E se alguém falsificar o GPS?"** Ver a secção 5. O pior caso está limitado
  pelo servidor: 5 visitas por dia, uma por ecoponto, e só dentro do concelho.
- **"Porque não Kotlin e coroutines?"** A cadeira foi em Java. Em Java usa-se
  `ExecutorService` + `LiveData.postValue`. O excerto mostra a versão com coroutines.
- **"Funciona sem rede?"** Sim: o mapa e os produtos consultados ficam em cache
  (Room), e o ranking mostra o último guardado com um aviso.
- **"Como sabem que as regras funcionam?"** Há 85 testes das regras contra o
  emulador do Firestore, e os testes de interface correm contra os emuladores
  sem tocar nos dados reais.
