// Testes das regras de segurança do Firestore: o sistema de pontos não pode ser
// enganado por um utilizador que escreva diretamente na base de dados.
//
// Correr (a partir da pasta testes-regras):
//   npm install
//   npx firebase-tools emulators:exec --only firestore --project demo-ecoponto "node --test"

import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, test } from 'node:test';
import {
  assertFails, assertSucceeds, initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  doc, getDoc, runTransaction, serverTimestamp, setDoc, updateDoc, writeBatch, deleteDoc,
  collection, query, where, orderBy, limit, getDocs, getCountFromServer,
} from 'firebase/firestore';

// Mesmas fórmulas de Gamification.java e do firestore.rules.
const DIA = 86_400_000;
const hoje = () => Math.floor(Date.now() / DIA);
const semana = () => Math.floor((Date.now() + 3 * DIA) / (7 * DIA));
const mes = () => { const d = new Date(); return d.getUTCFullYear() * 100 + d.getUTCMonth() + 1; };

const perfil = (pontos = 0) => ({
  nome: 'Ana', versao: 2, pontos,
  semana: semana(), pontosSemana: 0, mes: mes(), pontosMes: 0,
  dia: hoje(), visitasHoje: 0, reportesHoje: 0, streak: 1, ultimoDia: hoje(),
});
const publico = (p) => ({
  nome: p.nome, pontos: p.pontos, semana: p.semana,
  pontosSemana: p.pontosSemana, mes: p.mes, pontosMes: p.pontosMes,
});

let env;
// Contas com o email confirmado (como as contas Google ou depois de abrir o link).
const verificada = { email_verified: true };
const ana = () => env.authenticatedContext('ana', verificada).firestore();
const rui = () => env.authenticatedContext('rui', verificada).firestore();
const camara = () => env.authenticatedContext('camara', verificada).firestore();
const anaSemEmail = () => env.authenticatedContext('ana', { email_verified: false }).firestore();

const reporteBase = {
  uid: 'ana', tipo: 'Caixote cheio', descricao: '', lat: 40.27, lng: -7.49,
  foto: 'abc', estado: 'Pendente', criadoEm: new Date(),
};
const recolhaBase = {
  uid: 'ana', tipo: 'Móveis', descricao: 'Sofá', morada: 'Rua X', data: '01/12/2026',
  estado: 'Pendente', criadoEm: new Date(),
};

/** Escreve dados sem passar pelas regras (estado inicial dos testes). */
const semRegras = (fn) => env.withSecurityRulesDisabled((ctx) => fn(ctx.firestore()));

/** A visita tal como a app a faz: registo + pontos na mesma transação. */
function visitar(db, ecopontoId, { pontos = 20, dia = hoje(), visitasSoma = 1, lat = 40.27, lng = -7.49 } = {}) {
  const id = `${ecopontoId}_${dia}`;
  return runTransaction(db, async (t) => {
    const u = doc(db, 'users/ana');
    const s = (await t.get(u)).data();
    t.set(doc(db, `users/ana/checkins/${id}`), {
      ecopontoId, nome: 'Ecoponto', dia, lat, lng, criadoEm: serverTimestamp(),
    });
    const mesmoDia = s.dia === hoje();
    t.update(u, {
      pontos: s.pontos + pontos,
      semana: semana(), pontosSemana: (s.semana === semana() ? s.pontosSemana : 0) + pontos,
      mes: mes(), pontosMes: (s.mes === mes() ? s.pontosMes : 0) + pontos,
      dia: hoje(),
      visitasHoje: (mesmoDia ? s.visitasHoje : 0) + visitasSoma,
      reportesHoje: mesmoDia ? s.reportesHoje : 0,
      ultimaVisita: id,
    });
  });
}

/** Reporte tal como a app o cria: sem pontos, com a foto num documento à parte. */
function criarReporte(db, id, uid = 'ana') {
  const b = writeBatch(db);
  b.set(doc(db, `reports/${id}`), {
    uid, tipo: 'Caixote cheio', descricao: '', lat: 40.27, lng: -7.49,
    estado: 'Pendente', criadoEm: serverTimestamp(),
  });
  b.set(doc(db, `reports/${id}/foto/imagem`), { base64: 'abc' });
  return b.commit();
}

/** Prémio de um reporte resolvido, tal como a app o reclama: +10 e registo do prémio. */
function reclamar(db, id, pontos = 10) {
  return runTransaction(db, async (t) => {
    const u = doc(db, 'users/ana');
    const s = (await t.get(u)).data();
    t.set(doc(db, `reports/${id}/premio/p`), { criadoEm: serverTimestamp() });
    const mesmoDia = s.dia === hoje();
    t.update(u, {
      pontos: s.pontos + pontos,
      semana: semana(), pontosSemana: (s.semana === semana() ? s.pontosSemana : 0) + pontos,
      mes: mes(), pontosMes: (s.mes === mes() ? s.pontosMes : 0) + pontos,
      dia: hoje(),
      visitasHoje: mesmoDia ? s.visitasHoje : 0,
      reportesHoje: (mesmoDia ? s.reportesHoje : 0) + 1,
      ultimoReport: id,
    });
  });
}

/** Coloca um reporte da Ana num estado (como se fosse a Câmara). */
const comEstado = (id, estado) => semRegras((db) => setDoc(doc(db, `reports/${id}`), {
  uid: 'ana', tipo: 'Caixote cheio', descricao: '', lat: 40.27, lng: -7.49,
  estado, criadoEm: new Date(),
}));

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-ecoponto',
    firestore: { rules: readFileSync('../firestore.rules', 'utf8') },
  });
});
after(() => env.cleanup());
beforeEach(() => env.clearFirestore());

describe('perfil', () => {
  test('cria-se um perfil novo com 0 pontos', async () => {
    await assertSucceeds(setDoc(doc(ana(), 'users/ana'), perfil(0)));
  });

  test('não se pode criar um perfil já com pontos', async () => {
    await assertFails(setDoc(doc(ana(), 'users/ana'), perfil(500)));
  });

  test('não se pode criar o perfil de outra pessoa', async () => {
    await assertFails(setDoc(doc(rui(), 'users/ana'), perfil(0)));
  });

  test('pode-se mudar o nome, mas não os pontos diretamente', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0)));
    await assertSucceeds(updateDoc(doc(ana(), 'users/ana'),
      { nome: 'Ana Silva', nomeAlteradoEm: serverTimestamp() }));
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { pontos: 99999 }));
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { pontosSemana: 500, pontos: 500 }));
  });

  test('o streak só sobe um dia de cada vez, com a data do servidor', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'),
      { ...perfil(0), streak: 4, ultimoDia: hoje() - 1 }));
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { streak: 50, ultimoDia: hoje() }));
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { streak: 5, ultimoDia: hoje() + 1 }));
    await assertSucceeds(updateDoc(doc(ana(), 'users/ana'), { streak: 5, ultimoDia: hoje() }));
  });

  test('perfil antigo migra mantendo os pontos, mas não os pode aumentar', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'),
      { nome: 'Ana', pontos: 30, streak: 1, ultimoDia: '2026-11-11', semana: '2026-W46' }));
    await assertFails(setDoc(doc(ana(), 'users/ana'), perfil(1000)));
    await assertSucceeds(setDoc(doc(ana(), 'users/ana'), perfil(30)));
  });
});

describe('visitas a ecopontos', () => {
  beforeEach(() => semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0))));

  test('uma visita válida dá +20', async () => {
    await assertSucceeds(visitar(ana(), 101));
    const s = (await getDoc(doc(ana(), 'users/ana'))).data();
    assert.equal(s.pontos, 20);
    assert.equal(s.visitasHoje, 1);
  });

  test('uma visita fora do concelho da Covilhã é recusada (GPS inventado)', async () => {
    await assertFails(visitar(ana(), 101, { lat: 38.72, lng: -9.14 })); // Lisboa
    await assertFails(visitar(ana(), 101, { lat: 'perto', lng: -7.49 }));
  });

  test('a mesma visita no mesmo dia não volta a dar pontos', async () => {
    await assertSucceeds(visitar(ana(), 101));
    await assertFails(visitar(ana(), 101));
  });

  test('não se pode pedir mais de 20 pontos por visita', async () => {
    await assertFails(visitar(ana(), 101, { pontos: 200 }));
  });

  test('pontos sem o registo da visita são recusados', async () => {
    await assertFails(updateDoc(doc(ana(), 'users/ana'), {
      pontos: 20, pontosSemana: 20, pontosMes: 20, visitasHoje: 1, ultimaVisita: '101_' + hoje(),
    }));
  });

  test('não se pode fingir uma visita noutro dia', async () => {
    await assertFails(visitar(ana(), 101, { dia: hoje() + 1 }));
  });

  test('máximo de 5 visitas com pontos por dia', async () => {
    for (let i = 1; i <= 5; i++) await assertSucceeds(visitar(ana(), 200 + i));
    await assertFails(visitar(ana(), 206));
  });
test('ecopontos da comunidade (id negativo) não dão pontos', async () => {
  await assertFails(visitar(ana(), -12345));
});
  test('não se pode apagar nem alterar uma visita', async () => {
    await assertSucceeds(visitar(ana(), 101));
    await assertFails(updateDoc(doc(ana(), `users/ana/checkins/101_${hoje()}`), { dia: 1 }));
  });
});

describe('contentores do lixo comum', () => {
  beforeEach(() => semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0))));

  test('um contentor do lixo comum (OpenStreetMap) não dá pontos', async () => {
    await assertFails(visitar(ana(), 20000000000000 + 5));
  });

  // (Os ids da EGF passam de 2^53 e o SDK de JavaScript não os representa
  // exatamente; o intervalo da EGF está na mesma função contentorLixoComum().)

  test('um ecoponto normal continua a dar pontos', async () => {
    await assertSucceeds(visitar(ana(), 12345));
  });
});

describe('reportes', () => {
  beforeEach(() => semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0))));

  test('criar um reporte (com a foto à parte) é aceite e não dá pontos', async () => {
    await assertSucceeds(criarReporte(ana(), 'r1'));
    assert.equal((await getDoc(doc(ana(), 'users/ana'))).data().pontos, 0);
  });

  test('os pontos só chegam depois de a Câmara o resolver', async () => {
    await comEstado('r1', 'Pendente');
    await assertFails(reclamar(ana(), 'r1'));
    await comEstado('r1', 'Resolvido');
    await assertSucceeds(reclamar(ana(), 'r1'));
    assert.equal((await getDoc(doc(ana(), 'users/ana'))).data().pontos, 10);
  });

  test('o prémio de um reporte só se recebe uma vez', async () => {
    await comEstado('r1', 'Resolvido');
    await assertSucceeds(reclamar(ana(), 'r1'));
    await assertFails(reclamar(ana(), 'r1'));
  });

  test('não se pode pedir mais de 10 pontos por reporte', async () => {
    await comEstado('r1', 'Resolvido');
    await assertFails(reclamar(ana(), 'r1', 100));
  });

  test('máximo de 3 reportes premiados por dia', async () => {
    for (let i = 1; i <= 4; i++) await comEstado(`r${i}`, 'Resolvido');
    for (let i = 1; i <= 3; i++) await assertSucceeds(reclamar(ana(), `r${i}`));
    await assertFails(reclamar(ana(), 'r4'));
  });

  test('ninguém recebe o prémio do reporte de outra pessoa', async () => {
    await semRegras((db) => setDoc(doc(db, 'reports/rr'), {
      uid: 'rui', tipo: 'Caixote cheio', descricao: '', lat: 40.27, lng: -7.49,
      estado: 'Resolvido', criadoEm: new Date(),
    }));
    await assertFails(reclamar(ana(), 'rr'));
  });

  test('não se pode criar um reporte já "Resolvido" nem em nome de outro', async () => {
    const base = {
      uid: 'ana', tipo: 'Caixote cheio', descricao: '', lat: 40.27, lng: -7.49,
      estado: 'Pendente', criadoEm: serverTimestamp(),
    };
    await assertFails(setDoc(doc(ana(), 'reports/x1'), { ...base, estado: 'Resolvido' }));
    await assertFails(setDoc(doc(rui(), 'reports/x2'), base));
  });

  test('a foto só é lida pelo autor (e pelo gestor)', async () => {
    await assertSucceeds(criarReporte(ana(), 'r1'));
    await assertSucceeds(getDoc(doc(ana(), 'reports/r1/foto/imagem')));
    await assertFails(getDoc(doc(rui(), 'reports/r1/foto/imagem')));
  });

  test('ninguém põe uma foto no reporte de outra pessoa', async () => {
    await assertSucceeds(criarReporte(ana(), 'r1'));
    await assertFails(setDoc(doc(rui(), 'reports/r1/foto/imagem'), { base64: 'x' }));
  });

  test('cada um só lê os seus reportes', async () => {
    await assertSucceeds(criarReporte(ana(), 'r1'));
    await assertSucceeds(getDoc(doc(ana(), 'reports/r1')));
    await assertFails(getDoc(doc(rui(), 'reports/r1')));
  });
});

describe('ecopontos da comunidade', () => {
  const novo = (lat, lon) => ({
    uid: 'ana', nome: 'Ecoponto', lat, lon, tipos: 'Vidro', criadoEm: serverTimestamp(),
  });

  test('aceita um ecoponto na Covilhã', async () => {
    await assertSucceeds(setDoc(doc(ana(), 'ecopontos_comunidade/c1'), novo(40.2717, -7.4975)));
  });

  test('recusa um ecoponto fora do concelho (Lisboa)', async () => {
    await assertFails(setDoc(doc(ana(), 'ecopontos_comunidade/c2'), novo(38.7223, -9.1393)));
  });

  test('recusa criar em nome de outra pessoa', async () => {
    await assertFails(setDoc(doc(rui(), 'ecopontos_comunidade/c3'), novo(40.2717, -7.4975)));
  });
});

describe('ranking', () => {
  beforeEach(() => semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(40))));

  test('o perfil completo só é lido pelo dono', async () => {
    await assertSucceeds(getDoc(doc(ana(), 'users/ana')));
    await assertFails(getDoc(doc(rui(), 'users/ana')));
  });

  test('o ranking é lido por todos os autenticados; sem sessão não', async () => {
    await semRegras((db) => setDoc(doc(db, 'ranking/ana'), publico(perfil(40))));
    await assertSucceeds(getDoc(doc(rui(), 'ranking/ana')));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), 'ranking/ana')));
  });

  test('o ranking tem de ser cópia exata do perfil', async () => {
    await assertSucceeds(setDoc(doc(ana(), 'ranking/ana'), publico(perfil(40))));
    await assertFails(setDoc(doc(ana(), 'ranking/ana'), publico(perfil(9999))));
  });

  test('o ranking não aceita campos extra (ex.: localização)', async () => {
    await assertFails(setDoc(doc(ana(), 'ranking/ana'),
      { ...publico(perfil(40)), ultimaVisita: '101_' + hoje() }));
  });

  test('ninguém escreve no ranking de outra pessoa', async () => {
    await assertFails(setDoc(doc(rui(), 'ranking/ana'), publico(perfil(40))));
  });

  test('pode-se sair do ranking: perfil marcado e entrada apagada', async () => {
    await semRegras((db) => setDoc(doc(db, 'ranking/ana'), publico(perfil(40))));
    const db = ana();
    const b = writeBatch(db);
    b.update(doc(db, 'users/ana'), { ocultoRanking: true });
    b.delete(doc(db, 'ranking/ana'));
    await assertSucceeds(b.commit());
  });

  test('quem está oculto não volta a aparecer no ranking sem desligar a opção', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'), { ...perfil(40), ocultoRanking: true }));
    await assertFails(setDoc(doc(ana(), 'ranking/ana'), publico(perfil(40))));
  });

  test('voltar ao ranking: desliga a opção e recria a entrada', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'), { ...perfil(40), ocultoRanking: true }));
    const db = ana();
    const b = writeBatch(db);
    b.update(doc(db, 'users/ana'), { ocultoRanking: false });
    b.set(doc(db, 'ranking/ana'), publico(perfil(40)));
    await assertSucceeds(b.commit());
  });

  test('ninguém apaga a entrada de outra pessoa no ranking', async () => {
    await semRegras((db) => setDoc(doc(db, 'ranking/ana'), publico(perfil(40))));
    await assertFails(deleteDoc(doc(rui(), 'ranking/ana')));
  });

  test('a opção de privacidade não serve para mexer nos pontos', async () => {
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { ocultoRanking: 'sim' }));
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { ocultoRanking: true, pontos: 9999 }));
  });
});
describe('gestão (Câmara)', () => {
  beforeEach(() => semRegras(async (db) => {
    await setDoc(doc(db, 'gestores/camara'), { nome: 'Câmara da Covilhã' });
    await setDoc(doc(db, 'reports/r1'), reporteBase);
    await setDoc(doc(db, 'recolhas/c1'), recolhaBase);
  }));

  const resolver = (db, extra = {}) => updateDoc(doc(db, 'reports/r1'), {
    estado: 'Resolvido', resposta: 'Contentor esvaziado.', atualizadoEm: serverTimestamp(), ...extra,
  });

  test('o gestor lê reportes de qualquer munícipe; outro munícipe não', async () => {
    await assertSucceeds(getDoc(doc(camara(), 'reports/r1')));
    await assertFails(getDoc(doc(rui(), 'reports/r1')));
  });

  test('o gestor muda o estado e responde', async () => {
    await assertSucceeds(resolver(camara()));
  });

  test('o gestor não pode alterar a foto, a descrição ou o autor', async () => {
    await assertFails(resolver(camara(), { foto: 'outra' }));
    await assertFails(resolver(camara(), { uid: 'rui' }));
  });

  test('só são aceites estados conhecidos', async () => {
    await assertFails(resolver(camara(), { estado: 'Apagado' }));
  });

  test('o munícipe não muda o estado do seu próprio reporte', async () => {
    await assertFails(resolver(ana()));
  });

  test('ninguém se consegue tornar gestor pela app', async () => {
    await assertFails(setDoc(doc(ana(), 'gestores/ana'), { nome: 'Ana' }));
  });

  test('o gestor agenda uma recolha de volumosos', async () => {
    await assertSucceeds(updateDoc(doc(camara(), 'recolhas/c1'), {
      estado: 'Agendada', resposta: 'Recolha a 01/12.', atualizadoEm: serverTimestamp(),
    }));
  });

  test('ninguém apaga reportes', async () => {
    await assertFails(deleteDoc(doc(camara(), 'reports/r1')));
  });
});
// As mesmas consultas que UserRepository.ranking() e posicao() fazem.
describe('consultas do ranking', () => {
  const entrada = (nome, pontosSemana, freguesia) => ({
    ...publico({ ...perfil(pontosSemana), nome, pontosSemana, pontosMes: pontosSemana }),
    ...(freguesia ? { freguesia } : {}),
  });
  beforeEach(() => semRegras(async (db) => {
    await setDoc(doc(db, 'ranking/a'), entrada('Ana', 90, 'Paul'));
    await setDoc(doc(db, 'ranking/b'), entrada('Bea', 60, 'Paul'));
    await setDoc(doc(db, 'ranking/c'), entrada('Rui', 60));
    await setDoc(doc(db, 'ranking/d'), entrada('Zé', 0));
    // Pontuou noutra semana: não conta para a semana atual.
    await setDoc(doc(db, 'ranking/e'), { ...entrada('Velho', 500), semana: semana() - 1 });
  }));
  const semanaAtual = (db, acimaDe, freguesia) => query(collection(db, 'ranking'),
    ...(freguesia ? [where('freguesia', '==', freguesia)] : []),
    where('semana', '==', semana()), where('pontosSemana', '>', acimaDe),
    orderBy('pontosSemana', 'desc'));

  test('top da semana: ordenado no servidor, sem quem tem 0 nem quem é de outra semana', async () => {
    const r = await assertSucceeds(getDocs(query(semanaAtual(rui(), 0), limit(50))));
    // Empate entre b e c: o Firestore desempata pelo id, na mesma direção (desc).
    assert.deepEqual(r.docs.map((d) => d.id), ['a', 'c', 'b']);
  });

  test('posição contada no servidor (empates partilham o lugar)', async () => {
    const acima = await assertSucceeds(getCountFromServer(semanaAtual(rui(), 60)));
    const total = await assertSucceeds(getCountFromServer(semanaAtual(rui(), 0)));
    assert.equal(acima.data().count + 1, 2); // 60 pontos: 2.º, empatado
    assert.equal(total.data().count, 3);
  });

  test('por freguesia só conta quem a escolheu', async () => {
    const total = await getCountFromServer(semanaAtual(rui(), 0, 'Paul'));
    assert.equal(total.data().count, 2);
  });

  test('o convidado também vê o top', async () => {
    const conv = env.authenticatedContext('conv', { firebase: { sign_in_provider: 'anonymous' } }).firestore();
    await assertSucceeds(getDocs(query(semanaAtual(conv, 0), limit(50))));
  });

  test('sem sessão não se lê nem se conta', async () => {
    const anon = env.unauthenticatedContext().firestore();
    await assertFails(getDocs(query(semanaAtual(anon, 0), limit(50))));
    await assertFails(getCountFromServer(semanaAtual(anon, 0)));
  });
});

describe('contactos úteis', () => {
  const contacto = { nome: 'Câmara', telefone: '275 330 600', temas: ['volumosos'] };
  const gestorCamara = () => semRegras((db) => setDoc(doc(db, 'gestores/camara'), { nome: 'Câmara' }));

  test('todos leem, incluindo convidados; sem sessão não', async () => {
    await semRegras((db) => setDoc(doc(db, 'contactos/camara'), contacto));
    const conv = env.authenticatedContext('conv', { firebase: { sign_in_provider: 'anonymous' } }).firestore();
    await assertSucceeds(getDoc(doc(conv, 'contactos/camara')));
    await assertSucceeds(getDoc(doc(ana(), 'contactos/camara')));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), 'contactos/camara')));
  });

  test('só o gestor corrige um contacto', async () => {
    await gestorCamara();
    await assertSucceeds(setDoc(doc(camara(), 'contactos/camara'), contacto));
    await assertFails(setDoc(doc(ana(), 'contactos/camara'), contacto));
  });

  test('o telefone tem de ser um número e não se aceitam campos estranhos', async () => {
    await gestorCamara();
    await assertFails(setDoc(doc(camara(), 'contactos/x'), { ...contacto, telefone: 'liga-me' }));
    await assertFails(setDoc(doc(camara(), 'contactos/x'), { ...contacto, script: '<b>' }));
    await assertFails(setDoc(doc(camara(), 'contactos/x'), { ...contacto, site: 'javascript:alert(1)' }));
    await assertSucceeds(setDoc(doc(camara(), 'contactos/x'), { ...contacto, site: 'https://www.linhadareciclagem.pt/' }));
  });
});

describe('convidado (sessão anónima)', () => {
  // Mesmo formato do token que o Firebase Auth dá a "Entrar como convidado".
  const conv = () => env.authenticatedContext('conv', {
    firebase: { sign_in_provider: 'anonymous' },
  }).firestore();

  test('vê o ranking e os ecopontos da comunidade', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'ranking/ana'), publico(perfil(40)));
      await setDoc(doc(db, 'ecopontos_comunidade/e1'),
        { uid: 'ana', nome: 'Ecoponto', lat: 40.28, lon: -7.5, tipos: 'Vidro' });
    });
    await assertSucceeds(getDoc(doc(conv(), 'ranking/ana')));
    await assertSucceeds(getDoc(doc(conv(), 'ecopontos_comunidade/e1')));
  });

  test('não cria perfil, por isso não ganha pontos nem tem streak', async () => {
    await assertFails(setDoc(doc(conv(), 'users/conv'), perfil(0)));
  });

  test('não entra no ranking', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/conv'), perfil(0)));
    await assertFails(setDoc(doc(conv(), 'ranking/conv'), publico(perfil(0))));
  });

  test('não regista visitas a ecopontos', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/conv'), perfil(0)));
    const id = `101_${hoje()}`;
    const db = conv();
    const b = writeBatch(db);
    b.set(doc(db, `users/conv/checkins/${id}`), {
      ecopontoId: 101, nome: 'Ecoponto', dia: hoje(), lat: 40.27, lng: -7.49,
      criadoEm: serverTimestamp(),
    });
    b.update(doc(db, 'users/conv'), { pontos: 20, pontosSemana: 20, pontosMes: 20,
      visitasHoje: 1, ultimaVisita: id });
    await assertFails(b.commit());
  });

  test('não faz reportes', async () => {
    await assertFails(criarReporte(conv(), 'r9', 'conv'));
  });

  test('não pede recolhas de volumosos', async () => {
    await assertFails(setDoc(doc(conv(), 'recolhas/c9'), { ...recolhaBase, uid: 'conv' }));
  });

  test('não acrescenta ecopontos ao mapa', async () => {
    await assertFails(setDoc(doc(conv(), 'ecopontos_comunidade/e9'),
      { uid: 'conv', nome: 'Ecoponto', lat: 40.28, lon: -7.5, tipos: 'Vidro' }));
  });

  test('mesmo registado em /gestores, um convidado não é gestor', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'gestores/conv'), { nome: 'X' });
      await setDoc(doc(db, 'reports/r1'), { ...reporteBase, criadoEm: new Date() });
    });
    await assertFails(getDoc(doc(conv(), 'reports/r1')));
    await assertFails(updateDoc(doc(conv(), 'reports/r1'), {
      estado: 'Resolvido', resposta: '', atualizadoEm: serverTimestamp(),
    }));
  });

  test('uma conta registada continua a poder fazer tudo isto', async () => {
    await assertSucceeds(setDoc(doc(ana(), 'users/ana'), perfil(0)));
    await assertSucceeds(criarReporte(ana(), 'r8'));
    await assertSucceeds(setDoc(doc(ana(), 'ecopontos_comunidade/e8'),
      { uid: 'ana', nome: 'Ecoponto', lat: 40.28, lon: -7.5, tipos: 'Vidro' }));
  });
});

describe('nome público (moderação)', () => {
  const mudar = (db, nome) => updateDoc(doc(db, 'users/ana'),
    { nome, nomeAlteradoEm: serverTimestamp() });
  beforeEach(() => semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0))));

  test('aceita nomes normais, com acentos, hífen e apóstrofo', async () => {
    for (const n of ['Zé Luís', "Joana D'Arc", 'Ana-Rita', 'Gonçalo']) {
      await semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0)));
      await assertSucceeds(mudar(ana(), n));
    }
  });

  test('recusa nomes curtos, longos, com números, símbolos ou emails', async () => {
    for (const n of ['Al', 'A'.repeat(25), 'ana123', 'ana@mail.pt', '***', ' Ana', 'Ana  Rita',
      'Ana\u200bRita', '😀😀😀']) {
      await assertFails(mudar(ana(), n));
    }
  });

  test('recusa nomes que imitam a Câmara ou a equipa', async () => {
    for (const n of ['Câmara Covilhã', 'Admin', 'Gestor Rui', 'EcoSpot Oficial', 'Resiestrela']) {
      await assertFails(mudar(ana(), n));
    }
  });

  test('só se muda o nome uma vez a cada 30 dias', async () => {
    await assertSucceeds(mudar(ana(), 'Ana Silva'));
    await assertFails(mudar(ana(), 'Ana Costa'));
    await semRegras((db) => updateDoc(doc(db, 'users/ana'),
      { nomeAlteradoEm: new Date(Date.now() - 31 * DIA) }));
    await assertSucceeds(mudar(ana(), 'Ana Costa'));
  });

  test('a data da mudança vem do servidor (não se pode recuar o prazo)', async () => {
    await assertFails(updateDoc(doc(ana(), 'users/ana'),
      { nome: 'Ana Silva', nomeAlteradoEm: new Date(Date.now() - 40 * DIA) }));
  });

  test('voltar a "Munícipe" é sempre possível', async () => {
    await assertSucceeds(mudar(ana(), 'Ana Silva'));
    await assertSucceeds(updateDoc(doc(ana(), 'users/ana'), { nome: 'Munícipe' }));
  });

  test('o gestor repõe um nome denunciado, mas não escolhe outro', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'gestores/camara'), { nome: 'Câmara' });
      await setDoc(doc(db, 'ranking/ana'), publico(perfil(0)));
    });
    const cdb = camara();
    const b = writeBatch(cdb);
    b.update(doc(cdb, 'users/ana'), { nome: 'Munícipe' });
    b.update(doc(cdb, 'ranking/ana'), { nome: 'Munícipe' });
    await assertSucceeds(b.commit());
    await assertFails(updateDoc(doc(camara(), 'users/ana'), { nome: 'Outro Nome' }));
    await assertFails(updateDoc(doc(camara(), 'users/ana'), { pontos: 999 }));
    await assertFails(updateDoc(doc(rui(), 'ranking/ana'), { nome: 'Munícipe' }));
  });
});

describe('email por confirmar', () => {
  test('não ganha pontos nem faz reportes, mas pode usar o resto', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0)));
    await assertFails(criarReporte(anaSemEmail(), 'r1'));
    await assertFails(setDoc(doc(anaSemEmail(), 'recolhas/c1'), recolhaBase));
    await assertSucceeds(updateDoc(doc(anaSemEmail(), 'users/ana'), { freguesia: 'Boidobra' }));
  });

  test('a visita com pontos exige o email confirmado', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0)));
    await assertFails(visitar(anaSemEmail(), 101));
    await assertSucceeds(visitar(ana(), 101));
  });
});

describe('freguesia', () => {
  test('o ranking guarda a freguesia igual à do perfil', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'), { ...perfil(40), freguesia: 'Tortosendo' }));
    await assertSucceeds(setDoc(doc(ana(), 'ranking/ana'),
      { ...publico(perfil(40)), freguesia: 'Tortosendo' }));
    await assertFails(setDoc(doc(ana(), 'ranking/ana'),
      { ...publico(perfil(40)), freguesia: 'Boidobra' }));
  });

  test('mudar a freguesia não mexe em mais nada', async () => {
    await semRegras((db) => setDoc(doc(db, 'users/ana'), perfil(0)));
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { freguesia: 'Paul', pontos: 50 }));
    await assertFails(updateDoc(doc(ana(), 'users/ana'), { freguesia: 'X' }));
  });
});

describe('apagar a conta (RGPD)', () => {
  test('o próprio apaga o perfil, as visitas, o ranking, os reportes e os pedidos', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'users/ana'), perfil(20));
      await setDoc(doc(db, `users/ana/checkins/101_${hoje()}`), { ecopontoId: 101 });
      await setDoc(doc(db, 'ranking/ana'), publico(perfil(20)));
      await setDoc(doc(db, 'reports/r1'), { ...reporteBase });
      await setDoc(doc(db, 'reports/r1/foto/imagem'), { base64: 'abc' });
      await setDoc(doc(db, 'reports/r1/premio/p'), { criadoEm: new Date() });
      await setDoc(doc(db, 'recolhas/c1'), recolhaBase);
    });
    const db = ana();
    const b = writeBatch(db);
    b.delete(doc(db, `users/ana/checkins/101_${hoje()}`));
    b.delete(doc(db, 'users/ana'));
    b.delete(doc(db, 'ranking/ana'));
    b.delete(doc(db, 'reports/r1/foto/imagem'));
    b.delete(doc(db, 'reports/r1/premio/p'));
    b.delete(doc(db, 'reports/r1'));
    b.delete(doc(db, 'recolhas/c1'));
    await assertSucceeds(b.commit());
  });

  test('não se apaga uma visita sozinha (repetiria os pontos do dia)', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'users/ana'), perfil(20));
      await setDoc(doc(db, `users/ana/checkins/101_${hoje()}`), { ecopontoId: 101 });
    });
    await assertFails(deleteDoc(doc(ana(), `users/ana/checkins/101_${hoje()}`)));
  });

  test('não se apaga o prémio de um reporte sozinho (receberia os pontos outra vez)', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'reports/r1'), { ...reporteBase, estado: 'Resolvido' });
      await setDoc(doc(db, 'reports/r1/premio/p'), { criadoEm: new Date() });
    });
    await assertFails(deleteDoc(doc(ana(), 'reports/r1/premio/p')));
  });

  test('ninguém apaga os dados de outra pessoa', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'users/ana'), perfil(20));
      await setDoc(doc(db, 'reports/r1'), { ...reporteBase });
      await setDoc(doc(db, 'recolhas/c1'), recolhaBase);
    });
    await assertFails(deleteDoc(doc(rui(), 'users/ana')));
    await assertFails(deleteDoc(doc(rui(), 'reports/r1')));
    await assertFails(deleteDoc(doc(rui(), 'recolhas/c1')));
  });
});

describe('denúncia de nomes', () => {
  test('uma denúncia resolvida não dá os +10 pontos', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'users/ana'), perfil(0));
      await setDoc(doc(db, 'reports/d1'), {
        uid: 'ana', tipo: 'Nome impróprio no ranking', descricao: 'Nome: X · conta: rui',
        lat: 40.28, lng: -7.5, estado: 'Resolvido', criadoEm: new Date(),
      });
    });
    await assertFails(reclamar(ana(), 'd1'));
  });

  const denuncia = (de, contra, extra = {}) => ({
    uid: de, tipo: 'Nome impróprio no ranking', denunciado: contra,
    descricao: `Nome: X · conta: ${contra}`, estado: 'Pendente', criadoEm: serverTimestamp(), ...extra,
  });
  const comEntradaDoRui = () => semRegras((db) => setDoc(doc(db, 'ranking/rui'), publico(perfil(40))));

  test('denunciar um nome: id fixo, sem localização', async () => {
    await comEntradaDoRui();
    await assertSucceeds(setDoc(doc(ana(), 'reports/nome_ana_rui'), denuncia('ana', 'rui')));
  });

  test('a mesma pessoa não denuncia o mesmo nome duas vezes', async () => {
    await comEntradaDoRui();
    await assertSucceeds(setDoc(doc(ana(), 'reports/nome_ana_rui'), denuncia('ana', 'rui')));
    await assertFails(setDoc(doc(ana(), 'reports/nome_ana_rui'), denuncia('ana', 'rui')));
  });

  test('a denúncia não pode usar outro id nem ter localização', async () => {
    await comEntradaDoRui();
    await assertFails(setDoc(doc(ana(), 'reports/qualquer'), denuncia('ana', 'rui')));
    await assertFails(setDoc(doc(ana(), 'reports/nome_ana_rui'),
      denuncia('ana', 'rui', { lat: 40.28, lng: -7.5 })));
  });

  test('não se denuncia a si próprio nem quem não está no ranking', async () => {
    await comEntradaDoRui();
    await semRegras((db) => setDoc(doc(db, 'ranking/ana'), publico(perfil(40))));
    await assertFails(setDoc(doc(ana(), 'reports/nome_ana_ana'), denuncia('ana', 'ana')));
    await assertFails(setDoc(doc(ana(), 'reports/nome_ana_ze'), denuncia('ana', 'ze')));
  });

  test('um reporte normal não se pode disfarçar de denúncia sem as regras dela', async () => {
    await assertFails(setDoc(doc(ana(), 'reports/x1'), { ...reporteBase, criadoEm: serverTimestamp(),
      tipo: 'Nome impróprio no ranking' }));
  });

  test('saber se já denunciou: ler um id inexistente é permitido, um alheio não', async () => {
    await assertSucceeds(getDoc(doc(ana(), 'reports/nome_ana_rui')));
    await semRegras((db) => setDoc(doc(db, 'reports/r9'), { ...reporteBase, uid: 'rui' }));
    await assertFails(getDoc(doc(ana(), 'reports/r9')));
  });

  test('um reporte normal resolvido continua a dar os +10 pontos', async () => {
    await semRegras(async (db) => {
      await setDoc(doc(db, 'users/ana'), perfil(0));
      await setDoc(doc(db, 'reports/r1'), { ...reporteBase, estado: 'Resolvido' });
    });
    await assertSucceeds(reclamar(ana(), 'r1'));
  });
});
describe('recolhas de volumosos', () => {
  const novaRecolha = (extra = {}) => ({
    uid: 'ana', tipo: 'Móvel', descricao: 'Sofá', morada: 'Rua X', data: '01/12/2026',
    estado: 'Pendente', criadoEm: serverTimestamp(), ...extra,
  });

  test('uma conta confirmada pede uma recolha válida', async () => {
    await assertSucceeds(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha()));
  });

  test('não aceita campos extra', async () => {
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ prioridade: 'urgente' })));
  });

  test('só aceita os tipos que a app oferece', async () => {
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ tipo: 'Carro' })));
  });

  test('a data tem de estar no formato dd/mm/aaaa', async () => {
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ data: 'amanhã' })));
  });

  test('não se pode inventar a data de criação', async () => {
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ criadoEm: new Date(2020, 0, 1) })));
  });

  test('não se pode criar já "Agendada" nem em nome de outro', async () => {
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ estado: 'Agendada' })));
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ uid: 'rui' })));
  });

  test('descrição e morada não podem ficar vazias', async () => {
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ descricao: '' })));
    await assertFails(setDoc(doc(ana(), 'recolhas/n1'), novaRecolha({ morada: '' })));
  });
    test('o gestor não resolve um reporte criado por ele', async () => {
      await semRegras((db) => setDoc(doc(db, 'reports/r2'), { ...reporteBase, uid: 'camara' }));
      await assertFails(updateDoc(doc(camara(), 'reports/r2'), {
        estado: 'Resolvido', resposta: 'Feito.', atualizadoEm: serverTimestamp(),
      }));
    });
});
