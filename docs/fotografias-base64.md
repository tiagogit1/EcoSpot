# Fotografias dos reportes: porquê em Base64 no Firestore

Nota de apoio à apresentação. Explica uma decisão técnica que à primeira vista
parece estranha: as fotografias dos reportes não vão para um serviço de ficheiros,
ficam dentro da própria base de dados.

## O problema

Um reporte tem de levar uma fotografia até à Câmara. O sítio "normal" para guardar
ficheiros no Firebase é o **Cloud Storage**. Desde outubro de 2024, porém, os
projetos novos só conseguem criar um bucket do Storage no **plano Blaze** (pago,
com cartão associado). O projeto `ecoponto-pdm` está no **plano Spark** (gratuito)
e não queríamos associar um cartão a um projeto académico.

## A solução

A fotografia é guardada como texto (Base64) num documento do Firestore, que existe
no plano gratuito:

1. **Reduzir** (`Imagens.ler`): o lado maior passa a no máximo 800 px.
2. **Comprimir** (`Imagens.paraBase64`): JPEG com qualidade 60.
3. **Converter** para Base64 (cerca de +33 % de tamanho, por ser texto).
4. **Guardar à parte**, em `reports/{id}/foto/imagem` e não no próprio reporte.
   Assim, a lista de pedidos da Câmara carrega só o texto dos reportes, e a
   fotografia só é descarregada quando o gestor abre um reporte.

Tudo isto corre numa thread de fundo (`ReportViewModel`), porque comprimir uma
imagem é pesado.

## Limites e como estão protegidos

| Limite | Valor | Proteção |
|---|---|---|
| Tamanho máximo de um documento no Firestore | 1 MiB | as regras recusam fotos com 900 000 caracteres ou mais (`firestore.rules`, `match /foto/{f}`) |
| Fotografia depois de reduzida e comprimida | normalmente bem abaixo de 1 MiB | 800 px e JPEG 60 deixam margem para fotos com muito detalhe |
| Quem lê a fotografia | o autor e os gestores | regras do Firestore |

## Vantagens e desvantagens

**Vantagens**
- Funciona no plano gratuito, sem cartão.
- Um só serviço (Firestore) e um só conjunto de regras de segurança para o
  reporte e para a fotografia.
- Apagar a conta (RGPD) apaga também as fotografias, junto com o resto dos dados.
- Funciona sem rede: o Firestore guarda a escrita e envia-a quando a rede volta.

**Desvantagens**
- O Base64 ocupa cerca de um terço mais do que o ficheiro original.
- Não há URL direto nem cache de imagens do lado do servidor, como haveria no Storage.
- O limite de 1 MiB por documento obriga a reduzir a imagem: não serve para
  fotografias em resolução total.

## O que faríamos num produto real

Passar para o plano Blaze e guardar as fotografias no Cloud Storage, deixando no
Firestore só o caminho do ficheiro. A mudança fica contida em `PedidosRepository.criarReport`
e `GestaoRepository.obterFoto`, porque o resto da app não sabe onde a fotografia está.
