// Contas e dados de demonstração para os emuladores do Firebase (nunca o projeto real).
//
// Uso, com os emuladores já ligados (ver README, "Dados de demonstração"):
//   node testes-regras/dados-demo.mjs
//
// Escreve como administrador ("Bearer owner"), por isso não passa pelas regras:
// é a única forma de ter pontos sem ir fisicamente aos ecopontos.

const PROJETO = 'ecoponto-pdm';
const AUTH = 'http://127.0.0.1:9099';
const FIRESTORE = `http://127.0.0.1:8080/v1/projects/${PROJETO}/databases/(default)/documents`;
const ADMIN = { 'Content-Type': 'application/json', Authorization: 'Bearer owner' };

// Palavra-passe de todas as contas de teste (só existem nos emuladores).
const PALAVRA_PASSE = 'ecospot123';

const DIA_MS = 86_400_000;
const agora = Date.now();
const dia = Math.floor(agora / DIA_MS);
const semana = Math.floor((agora + 3 * DIA_MS) / (7 * DIA_MS)); // igual a Gamification.semana
const data = new Date(dia * DIA_MS);
const mes = data.getUTCFullYear() * 100 + data.getUTCMonth() + 1; // igual a Gamification.mes

// nome, email, freguesia, pontos (total, semana, mês), dias seguidos
const MUNICIPES = [
  ['Ana Martins', 'ana', 'Covilhã e Canhoso', 340, 60, 140, 6],
  ['Bruno Costa', 'bruno', 'Boidobra', 520, 80, 210, 12],
  ['Carla Sousa', 'carla', 'Covilhã e Canhoso', 410, 40, 120, 3],
  ['Diogo Pires', 'diogo', 'Tortosendo', 290, 100, 180, 9],
  ['Eva Ramos', 'eva', 'Teixoso e Sarzedo', 230, 20, 90, 2],
  ['Filipe Lopes', 'filipe', 'Paul', 160, 60, 60, 4],
  ['Gabriela Nunes', 'gabriela', 'Covilhã e Canhoso', 120, 0, 40, 1],
  ['Hugo Matias', 'hugo', 'Unhais da Serra', 80, 20, 20, 2],
];

function valor(v) {
  if (v === null) return { nullValue: null };
  if (v instanceof Date) return { timestampValue: v.toISOString() };
  if (typeof v === 'number') return Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v };
  if (typeof v === 'boolean') return { booleanValue: v };
  return { stringValue: v };
}

const campos = (o) => ({ fields: Object.fromEntries(Object.entries(o).map(([k, v]) => [k, valor(v)])) });

async function pedir(url, opcoes) {
  const r = await fetch(url, opcoes);
  if (!r.ok) throw new Error(`${opcoes.method} ${url}: ${r.status} ${await r.text()}`);
  return r.json();
}

const escrever = (caminho, dados) =>
  pedir(`${FIRESTORE}/${caminho}`, { method: 'PATCH', headers: ADMIN, body: JSON.stringify(campos(dados)) });

async function criarConta(nome, email) {
  const conta = await pedir(`${AUTH}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo`, {
    method: 'POST', headers: ADMIN,
    body: JSON.stringify({ email, password: PALAVRA_PASSE, displayName: nome }),
  });
  // Email confirmado: sem isto a app não deixa ganhar pontos.
  await pedir(`${AUTH}/identitytoolkit.googleapis.com/v1/projects/${PROJETO}/accounts:update`, {
    method: 'POST', headers: ADMIN,
    body: JSON.stringify({ localId: conta.localId, emailVerified: true }),
  });
  return conta.localId;
}

const haDias = (n, horas = 10) => new Date((dia - n) * DIA_MS + horas * 3_600_000);

async function main() {
  // Começa do zero para se poder correr várias vezes.
  await fetch(`${AUTH}/emulator/v1/projects/${PROJETO}/accounts`, { method: 'DELETE' });
  await fetch(`${FIRESTORE}`, { method: 'DELETE' });

  const uids = {};
  for (const [nome, id, freguesia, pontos, pontosSemana, pontosMes, streak] of MUNICIPES) {
    const uid = await criarConta(nome, `${id}@ecospot.test`);
    uids[id] = uid;
    const publico = { nome, pontos, semana, pontosSemana, mes, pontosMes, freguesia };
    await escrever(`users/${uid}`, {
      ...publico, versao: 2, dia, visitasHoje: 0, reportesHoje: 0, streak, ultimoDia: dia,
    });
    await escrever(`ranking/${uid}`, publico);
  }

  // Conta da Câmara (gestor).
  const gestor = await criarConta('Câmara da Covilhã', 'camara@ecospot.test');
  await escrever(`users/${gestor}`, {
    nome: 'Câmara da Covilhã', versao: 2, pontos: 0, semana, pontosSemana: 0, mes, pontosMes: 0,
    dia, visitasHoje: 0, reportesHoje: 0, streak: 1, ultimoDia: dia,
  });
  await escrever(`gestores/${gestor}`, { nome: 'Câmara da Covilhã' });

  // Reportes: alguns resolvidos (com resposta), outros à espera da Câmara.
  const reportes = [
    ['ana', 'Caixote cheio', 'O vidrão da Rua Comendador Campos Melo está a transbordar.', 40.2806, -7.5048, 'Resolvido', 'Esvaziado na manhã seguinte. Obrigado pelo aviso!', 6],
    ['ana', 'Caixote danificado', 'A tampa do contentor amarelo está partida.', 40.2771, -7.5089, 'Em resolução', 'Já pedimos a substituição da tampa.', 2],
    ['ana', 'Lixo fora do sítio', 'Sacos de lixo deixados ao lado do ecoponto.', 40.2829, -7.5021, 'Pendente', null, 0],
    ['bruno', 'Caixote cheio', 'Papelão cheio junto à escola.', 40.2690, -7.4930, 'Resolvido', 'Recolha feita.', 9],
    ['carla', 'Caixote danificado', 'Contentor de vidro sem a borracha da abertura.', 40.2850, -7.5070, 'Pendente', null, 1],
    ['diogo', 'Lixo fora do sítio', 'Monte de entulho ao lado do ecoponto.', 40.2550, -7.4700, 'Rejeitado', 'Entulho de obras não é recolhido pela Câmara: contacte a Resiestrela.', 4],
  ];
  for (const [quem, tipo, descricao, lat, lng, estado, resposta, dias] of reportes) {
    const r = { uid: uids[quem], tipo, descricao, lat, lng, estado, criadoEm: haDias(dias) };
    if (resposta) Object.assign(r, { resposta, atualizadoEm: haDias(Math.max(dias - 1, 0), 15) });
    await pedir(`${FIRESTORE}/reports`, { method: 'POST', headers: ADMIN, body: JSON.stringify(campos(r)) });
  }

  // Pedidos de recolha de volumosos.
  const dataPedido = (n) => {
    const d = new Date((dia + n) * DIA_MS);
    return `${String(d.getUTCDate()).padStart(2, '0')}/${String(d.getUTCMonth() + 1).padStart(2, '0')}/${d.getUTCFullYear()}`;
  };
  const recolhas = [
    ['ana', 'Colchão', 'Colchão de casal, sem estrado.', 'Rua Marquês d\'Ávila e Bolama 12, Covilhã', 3, 'Agendada', 'Recolha marcada para a manhã do dia pedido.'],
    ['bruno', 'Eletrodoméstico', 'Frigorífico antigo.', 'Rua da Escola 4, Boidobra', 5, 'Pendente', null],
    ['eva', 'Móvel', 'Sofá de três lugares.', 'Largo do Pelourinho 2, Teixoso', -2, 'Recolhida', 'Recolhido. Obrigado!'],
  ];
  for (const [quem, tipo, descricao, morada, emDias, estado, resposta] of recolhas) {
    const r = { uid: uids[quem], tipo, descricao, morada, data: dataPedido(emDias), estado, criadoEm: haDias(4) };
    if (resposta) Object.assign(r, { resposta, atualizadoEm: haDias(1, 15) });
    await pedir(`${FIRESTORE}/recolhas`, { method: 'POST', headers: ADMIN, body: JSON.stringify(campos(r)) });
  }

  console.log(`Criadas ${MUNICIPES.length} contas de munícipes e 1 da Câmara, ` +
    `${reportes.length} reportes e ${recolhas.length} pedidos de recolha.`);
  console.log('Munícipe principal: ana@ecospot.test   Câmara: camara@ecospot.test');
  console.log('Todas as contas usam a palavra-passe definida em PALAVRA_PASSE neste ficheiro.');
}

main().catch((e) => {
  console.error(e.message);
  console.error('Os emuladores estão ligados? (auth na porta 9099, firestore na 8080)');
  process.exit(1);
});
