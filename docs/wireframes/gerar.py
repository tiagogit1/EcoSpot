#!/usr/bin/env python3
"""Gera docs/wireframes/wireframes.html (wireframes da EcoSpot, A4 horizontal).
Converter em PDF:  "Google Chrome" --headless --print-to-pdf=EcoSpot_Wireframes.pdf wireframes.html
Os dados mostrados são fictícios (sem dados pessoais)."""
import os

AQUI = os.path.dirname(os.path.abspath(__file__))
FOLHA = ('<svg viewBox="0 0 24 24" class="svgfolha"><path d="M17 8C8 10 5.9 16.17 3.82 21.34l1.89.66.95-2.3'
         'c.48.17.98.3 1.34.3C19 20 22 3 22 3c-1 2-8 2.25-13 3.25S2 11.5 2 13.5s1.75 3.75 1.75 3.75C7 8 17 8 17 8z"/></svg>')

# ------------------------------------------------------------------ componentes
NAV = ['Mapa', 'Reportar', 'Triagem', 'Ranking', 'Perfil']
ICONE = {'Mapa': '▱', 'Reportar': '◉', 'Triagem': '▥', 'Ranking': '▮', 'Perfil': '●'}

def pin(n):
    return f'<span class="pin">{n}</span>'

def nav(ativo):
    if ativo is None:
        return ''
    itens = ''.join(
        f'<div class="ni{" on" if n == ativo else ""}"><i>{ICONE[n]}</i><span>{n}</span></div>' for n in NAV)
    return f'<div class="nav">{itens}</div>'

def telefone(corpo, ativo=None, extra='', estado='9:41'):
    return f'''<div class="tel"><div class="ecra">
  <div class="sb"><span>{estado}</span><span>▴ ◼</span></div>
  <div class="conteudo">{corpo}</div>{extra}{nav(ativo)}</div></div>'''

def btn(t, cls='', p=''):
    return f'<div class="btn {cls} rel">{t}{p}</div>'

def campo(t, valor='', erro='', cls='', p=''):
    v = f'<b>{valor}</b>' if valor else t
    rot = f'<em>{t}</em>' if valor else ''
    e = f'<div class="erro">{erro}</div>' if erro else ''
    return f'<div class="campo {cls} rel">{rot}{v}{p}</div>{e}'

def chip(t, on=False, cor=True):
    return f'<span class="chip{" on" if on else ""}">{"<i></i>" if cor else ""}{t}</span>'

def mapa(alt='60%', marcadores=True, extra=''):
    m = ''
    if marcadores:
        pos = [(12, 18), (30, 12), (52, 22), (70, 15), (20, 42), (44, 38), (62, 48), (80, 36),
               (15, 66), (36, 60), (58, 70), (76, 62), (28, 84), (50, 88)]
        m = ''.join(f'<span class="mk" style="left:{x}%;top:{y}%"></span>' for x, y in pos)
    return f'<div class="mapa rel" style="height:{alt}">{m}<span class="eu" style="left:47%;top:52%"></span>{extra}</div>'

def dialogo(corpo):
    return f'<div class="scrim"><div class="dlg">{corpo}</div></div>'

def topo_mapa(filtro='Todos'):
    f = ['Todos', 'Vidro', 'Papel', 'Embalagens', 'Pilhas']
    chips = ''.join(chip(x, x == filtro, x != 'Todos') for x in f)
    return f'''<div class="filtros">{chips}</div>
<div class="flutua" style="top:11mm;left:3mm"><span class="btn out pequeno rel">◎ Mais próximo{pin(2)}</span></div>
<div class="ctrl" style="top:14mm"><span>◎</span></div>
<div class="ctrl" style="top:44mm"><span>+</span><span>−</span><span>i</span></div>'''

# ------------------------------------------------------------------ ecrãs
E = {}

E['login'] = telefone(f'''
<div class="centro" style="margin-top:6mm"><div class="logo">{FOLHA}</div><div class="h2">EcoSpot</div>
<div class="sub">Gestão inteligente de resíduos</div></div>
{campo('Email')}{campo('Palavra-passe', cls='olho')}
<div class="lig dir">Esqueceste-te da palavra-passe?{pin(1)}</div>
{btn('Entrar')}{btn('Continuar com Google', 'out', pin(2))}
<div class="lig centro">Ainda não tens conta? Regista-te</div>
<div class="lig centro cinza rel">Entrar como convidado{pin(3)}</div>
<div class="mini centro rel">Ao continuar aceitas a Política de privacidade{pin(4)}</div>''')

E['registo'] = telefone(f'''
<div class="centro" style="margin-top:4mm"><div class="logo">{FOLHA}</div><div class="h2">EcoSpot</div></div>
{campo('Nome', 'ana123', 'Usa só letras, espaços, hífen e apóstrofo.', 'mal', pin(1))}
{campo('Email', 'ana.silva@exemplo.pt')}{campo('Palavra-passe', '••••••••', cls='olho')}
{btn('Criar conta', '', pin(2))}{btn('Continuar com Google', 'out')}
<div class="lig centro">Já tens conta? Inicia sessão</div>
<div class="lig centro cinza">Entrar como convidado</div>''')

E['recuperar'] = telefone(f'''
<div class="voltar">←</div>
<div class="centro"><div class="selo">✉</div></div>
<div class="passos rel"><i class="on"></i><i></i><i></i>{pin(1)}</div>
<div class="eti">Passo 1 de 3 · O teu email</div>
<div class="h2">Recuperar acesso</div>
<div class="p">Diz-nos o email da tua conta e enviamos-te um link para criares uma palavra-passe nova. Os teus pontos ficam guardados.</div>
{campo('Email', 'ana.silva@exemplo.pt')}
{btn('Enviar link', '', pin(2))}
<div class="lig centro">Voltar ao início de sessão</div>
<div class="caixa rel">Por segurança, a resposta é sempre a mesma, quer a conta exista ou não.{pin(3)}</div>''')

E['web_pp'] = telefone(f'''
<div class="url rel">🔒 ecoponto-pdm.web.app/acao{pin(1)}</div>
<div class="centro" style="margin-top:2mm"><b>{FOLHA} EcoSpot</b></div>
<div class="cartao">
<div class="centro"><div class="selo">🔒</div></div>
<div class="passos"><i class="on"></i><i class="on"></i><i class="on"></i></div>
<div class="eti">Passo 3 de 3 · Nova palavra-passe</div>
<div class="h3">Cria a tua nova palavra-passe</div>
<div class="p">Para a conta <b>ana.silva@exemplo.pt</b>.</div>
{campo('Nova palavra-passe', '••••••••', cls='olho')}{campo('Repetir', '••••••••', cls='olho')}
<div class="regras rel"><span class="ok">8 caracteres</span><span class="ok">Letras</span><span class="ok">Números</span><span class="ok">Iguais</span>{pin(2)}</div>
{btn('Guardar palavra-passe', '', pin(3))}
</div>''', estado='Browser')

E['mapa'] = telefone(topo_mapa() + f'''<div class="rel" style="height:100%">{mapa('100%')}
<span class="flutua pinsolto" style="left:30%;top:18%">{pin(3)}</span></div>''', 'Mapa',
    extra=f'<span class="pinfixo" style="left:2mm;top:9mm">{pin(1)}</span><span class="pinfixo" style="right:2mm;top:45mm">{pin(4)}</span>')

E['legenda'] = telefone(topo_mapa() + mapa('100%'), 'Mapa', extra=dialogo(f'''
<div class="h3">Legenda das cores</div>
<div class="leg"><span><i class="c1"></i>Embalagens (amarelo)</span><span><i class="c2"></i>Papel e cartão (azul)</span>
<span><i class="c3"></i>Vidro (verde)</span><span><i class="c4"></i>Pilhas (vermelho)</span>
<span><i class="c5"></i>Óleos alimentares (laranja)</span><span><i class="c6"></i>Roupa (roxo)</span>
<span><i class="c7"></i>Equipamentos elétricos (castanho)</span><span><i class="c8"></i>Lixo comum (verde-escuro)</span>
<span class="rel"><i class="q"></i>Quadrado: entrega numa loja{pin(1)}</span></div>
<div class="mini rel">Círculo: contentor na rua, dividido em fatias quando tem vários contentores. Os números são grupos: toca para aproximar.{pin(2)}</div>
<div class="acoes"><span>OK</span></div>'''))

def cartao_mapa(cat, nome, linhas, chips_, fonte, botoes, dica, pins):
    return f'''<div class="folha">
<div class="eti rel">{cat}{pins.get('cat','')}</div><div class="h3">{nome}</div>
{''.join(f'<div class="p0">{l}</div>' for l in linhas)}
<div class="chips rel">{''.join(chip(c) for c in chips_)}{pins.get('chips','')}</div>
<div class="mini">{fonte}</div>
<div class="duo">{botoes}</div><div class="mini">{dica}</div></div>'''

E['ecoponto'] = telefone(topo_mapa() + mapa('100%', extra='<span class="rota"></span><span class="mk sel" style="left:60%;top:30%"></span>'), 'Mapa',
    extra=cartao_mapa('Ecoponto na rua', 'Ecoponto (com contentor de lixo comum)',
        ['Em linha reta: 6 m', f'A pé: 30 m · 1 min'], ['Embalagens', 'Papel e cartão', 'Vidro', 'Lixo comum'],
        'Fonte: Linha da Reciclagem (Grupo EGF)',
        f'<span class="btn out rel">Traçar rota{pin(2)}</span><span class="btn rel">Ganhar pontos{pin(3)}</span>',
        'Estás no local. Recicla e ganha 20 pontos.', {'chips': pin(1)}))

E['loja'] = telefone(topo_mapa('Pilhas') + mapa('100%', marcadores=False, extra=''.join(
    f'<span class="mk q" style="left:{x}%;top:{y}%"></span>' for x, y in [(30, 30), (62, 22), (48, 55), (20, 70)])), 'Mapa',
    extra=cartao_mapa('Ponto de entrega numa loja', 'Meu Super', ['Em linha reta: 4,4 km'], ['Pilhas'],
        'Fonte: OpenStreetMap · as lojas que vendem pilhas têm de as receber gratuitamente (Regulamento UE 2023/1542).',
        '<span class="btn out">Traçar rota</span><span class="btn off">Ganhar pontos</span>',
        'Aproxima-te a menos de 15 m do local para ganhar pontos.', {'cat': pin(2)}),
    ) .replace('<span class="chip on"><i></i>Pilhas</span>', f'<span class="chip on rel"><i></i>Pilhas{pin(1)}</span>')

E['comunidade'] = telefone(topo_mapa() + mapa('100%'), 'Mapa',
    extra=cartao_mapa('Adicionado pela comunidade', 'Ecoponto', ['Em linha reta: 82 m'], ['Vidro', 'Papel e cartão'],
        'Adicionado pela comunidade',
        '<span class="btn out">Traçar rota</span><span class="btn off rel">Ganhar pontos' + pin(1) + '</span>',
        'Ecopontos adicionados pela comunidade não dão pontos.', {}) +
    f'<span class="pinfixo" style="left:28mm;top:62mm">{pin(2)}</span>')

E['semrede'] = telefone('<div class="faixa rel">Sem rede: estás a ver os dados guardados no telemóvel.' + pin(1) + '</div>'
    + topo_mapa().replace('top:11mm', 'top:17mm').replace('top:14mm', 'top:20mm').replace('top:44mm', 'top:50mm')
    + mapa('100%'), 'Mapa', extra=f'<span class="pinfixo" style="left:30mm;top:70mm">{pin(2)}</span>')

E['reportar'] = telefone(f'''<div class="h2">Reportar ocorrência</div>
{campo('Tipo de ocorrência ▾', p=pin(1))}{campo('Descrição (opcional)')}
<div class="foto rel">⊠{pin(2)}</div>{btn('Tirar fotografia', 'out')}
<div class="p0 rel">📍 Localização GPS: 40.27170, −7.49750{pin(3)}</div>
<div class="lig">Atualizar localização</div>{btn('Enviar reporte', '', pin(4))}''', 'Reportar')

E['email'] = telefone(f'''<div class="h2">Reportar ocorrência</div>
{campo('Tipo de ocorrência', 'Caixote cheio')}{campo('Descrição (opcional)')}<div class="foto">⊠</div>
{btn('Enviar reporte')}''', 'Reportar', extra=dialogo(f'''<div class="h3">✉ Confirma o teu email</div>
<div class="p">Para ganhares pontos, reportares e pedires recolhas, abre o link que enviámos para ana.silva@exemplo.pt. Assim evitamos contas falsas.</div>
<div class="acoes"><span class="rel">Reenviar email{pin(1)}</span><span>Cancelar</span><span class="rel">Já confirmei{pin(2)}</span></div>'''))

E['triagem'] = telefone(f'''<div class="h2">Onde deito isto?</div>
<div class="p">Lê o código de barras de uma embalagem para saber em que contentor a deves colocar.</div>
{btn('▥ Ler código de barras', '', pin(1))}
<div class="linha2"><div class="campo cresce rel">Ou escreve o código{pin(2)}</div><span class="btn out pequeno">Procurar</span></div>
<div class="sub2">Experimenta com um exemplo</div>
<div class="chips rel">{chip('Lata de Coca-Cola', cor=False)}{chip('Nutella', cor=False)}{chip('Pringles', cor=False)}{pin(3)}</div>
<div class="sub2">Consultas recentes</div>
<div class="lista"><div><span>Pringles Original<small>5053990156009</small></span><b>Amarelo</b></div>
<div><span>Amendoim com sal<small>5602586012047</small></span><b>Sem informação</b></div>
<div><span>Nutella<small>3017620422003</small></span><b>Amarelo + Verde</b></div></div>''', 'Triagem')

E['resultado'] = telefone(f'''<div class="h2">Onde deito isto?</div>
{btn('▥ Ler código de barras')}
<div class="linha2"><div class="campo cresce"><em>Código</em><b>5449000000996</b></div><span class="btn out pequeno">Procurar</span></div>
<div class="resultado rel"><div class="faixas"><i class="c1"></i></div><div>
<div class="mini">Coca-Cola Original</div><div class="h3">Ecoponto amarelo</div>
<div class="p0">Plástico, metal e pacotes de bebida</div><div class="mini">Dados: Open Food Facts (ODbL)</div></div>{pin(1)}</div>
<div class="lig rel">Ajudar a completar no Open Food Facts{pin(2)}</div>
<div class="sub2">Consultas recentes</div>
<div class="lista rel"><div><span>Coca-Cola Original<small>5449000000996</small></span><b>Amarelo</b></div>{pin(3)}</div>''', 'Triagem')

E['ranking'] = telefone(f'''<div class="h2">Ranking comunitário</div>
<div class="cart rel"><b>Aparecer no ranking</b><span class="mini">Os outros veem o teu nome e os teus pontos.</span><span class="tog on"></span>{pin(1)}</div>
<div class="tabs"><span>Semana</span><span>Mês</span><span class="on">Geral</span></div>
<div class="seg rel"><span class="on">Covilhã</span><span>A minha freguesia</span>{pin(2)}</div>
<div class="lista rk rel"><div><span>1.º Ana Silva (tu)<small>Brote</small></span><b>70 pts</b></div>
<div><span>2.º Tiago Costa<small>Semente</small></span><b>30 pts</b></div>
<div><span>3.º Munícipe<small>Semente</small></span><b>20 pts</b></div>{pin(3)}</div>''', 'Ranking')

E['denunciar'] = telefone(f'''<div class="h2">Ranking comunitário</div>
<div class="tabs"><span>Semana</span><span>Mês</span><span class="on">Geral</span></div>
<div class="seg"><span>Covilhã</span><span class="on">Boidobra</span></div>
<div class="lista rk"><div><span>1.º Nome Ofensivo<small>Árvore</small></span><b>500 pts</b></div>
<div><span>2.º Ana Silva (tu)<small>Brote</small></span><b>70 pts</b></div></div>''', 'Ranking', extra=dialogo(f'''
<div class="h3">Nome Ofensivo</div>
<div class="p">Este nome é ofensivo ou imita outra pessoa? A Câmara recebe a denúncia e pode repor o nome "Munícipe".</div>
<div class="acoes"><span>Cancelar</span><span class="rel">Denunciar{pin(1)}</span></div>'''))

E['perfil'] = telefone(f'''<div class="linha2"><div><div class="h3">Ana Silva</div><div class="mini">ana.silva@exemplo.pt</div></div><span class="redondo rel">⚙{pin(1)}</span></div>
<div class="aviso rel">✉ Confirma o teu email para começares a ganhar pontos. <b>Confirmar</b>{pin(2)}</div>
<div class="cart col rel"><div class="duo2"><div class="centro"><div class="grande">70</div><div class="mini">pontos</div></div>
<div class="centro"><div class="grande">🔥 1</div><div class="mini">dias seguidos</div></div></div>
<b>Nível: Brote</b><div class="barra"><i style="width:35%"></i></div>
<div class="mini">Faltam 130 pontos para Árvore</div><div class="mini">Hoje: 0/5 visitas · 0/3 reportes premiados</div>{pin(3)}</div>
{btn('Pedir recolha de volumosos', 'out')}
<div class="sub2">Os meus reportes</div>
<div class="lista"><div><span>Caixote cheio<small>Resposta: recolha amanhã</small></span><b>Em resolução</b></div></div>
<div class="fim">{btn('Terminar sessão', 'out')}</div>''', 'Perfil')

E['volumosos'] = telefone(f'''<div class="voltar">← <b>Recolha de volumosos</b></div>
<div class="p">Pede a recolha de monos (eletrodomésticos, móveis, colchões) à porta de casa.</div>
{campo('O que queres entregar? ▾')}{campo('Descrição (ex.: frigorífico e 2 cadeiras)')}
{campo('Morada de recolha', p=pin(1))}{campo('Data pretendida  ▦')}{btn('Pedir recolha')}
<div class="sub2">Os meus pedidos</div>
<div class="lista rel"><div><span>Eletrodoméstico<small>Recolha a 20/11/2026 · Rua Exemplo, 1<br>Câmara: recolhemos na terça-feira</small></span><b>Agendada</b></div>{pin(2)}</div>''')

def linha_def(t, s, p='', vermelho=False):
    return f'<div class="dl rel"><i>▢</i><div><b{" class=verm" if vermelho else ""}>{t}</b><small>{s}</small></div>{p}</div>'

E['definicoes'] = telefone(f'''<div class="voltar">← <b>Definições</b></div>
<div class="sec">Conta</div><div class="grupo">
{linha_def('Nome público', 'Ana Silva', pin(1))}{linha_def('Freguesia', 'Boidobra', pin(2))}
{linha_def('Email', 'ana.silva@exemplo.pt · Confirmado')}{linha_def('Mudar palavra-passe', 'Pede a palavra-passe atual')}</div>
<div class="sec">Aparência</div><div class="grupo"><div class="seg pq"><span>Sistema</span><span class="on">Claro</span><span>Escuro</span></div></div>
<div class="sec">Privacidade e dados</div><div class="grupo rel">
{linha_def('Política de privacidade', 'Que dados guardamos e porquê')}
{linha_def('Exportar os meus dados', 'Ficheiro JSON com tudo o que guardamos')}
{linha_def('Apagar conta', 'Apaga a conta e todos os teus dados', '', True)}{pin(3)}</div>
<div class="sec">Sobre</div><div class="grupo">{linha_def('Versão', 'EcoSpot 1.0 · PDM 2026/27')}</div>''')

E['nome'] = telefone(f'''<div class="voltar">← <b>Definições</b></div><div class="sec">Conta</div>
<div class="grupo">{linha_def('Nome público', 'Ana Silva')}{linha_def('Freguesia', 'Boidobra')}</div>''', extra=dialogo(f'''
<div class="h3">Nome público</div>
<div class="p rel">É o nome que os outros veem no ranking. Entre 3 e 24 letras. Só podes mudar uma vez a cada 30 dias.{pin(1)}</div>
{campo('Nome público', 'Câmara Covilhã', 'Esse nome está reservado (Câmara, equipa ou app).', 'mal', pin(2))}
<div class="mini dir">14/24</div>
<div class="acoes"><span>Cancelar</span><span class="rel">Guardar{pin(3)}</span></div>'''))

E['apagar'] = telefone(f'''<div class="voltar">← <b>Definições</b></div><div class="sec">Privacidade e dados</div>
<div class="grupo">{linha_def('Exportar os meus dados', 'Ficheiro JSON')}{linha_def('Apagar conta', 'Para sempre', '', True)}</div>''', extra=dialogo(f'''
<div class="h3">Apagar a conta?</div>
<div class="p rel">Vão ser apagados para sempre: o perfil e os pontos, as visitas, a entrada no ranking, os teus reportes (com fotografias), os pedidos de recolha e os ecopontos que acrescentaste.{pin(1)}</div>
<div class="p0">Confirma com a tua palavra-passe</div>
{campo('Palavra-passe', '••••••••', cls='olho', p=pin(2))}
<div class="acoes"><span>Cancelar</span><span class="verm">Apagar para sempre</span></div>'''))

E['notificacao'] = f'''<div class="tel"><div class="ecra bloqueio">
<div class="sb"><span>9:41</span><span>▴ ◼</span></div>
<div class="hora">9:41</div><div class="data">segunda-feira, 23 de novembro</div>
<div class="notif rel"><div class="mini">EcoSpot · agora</div><b>Reporte: Resolvido</b>
<div class="p0">Caixote cheio passou a "Resolvido".</div>{pin(1)}</div>
<div class="notif rel"><div class="mini">EcoSpot · há 2 h</div><b>Recolha: Agendada</b>
<div class="p0">Eletrodoméstico passou a "Agendada".</div>{pin(2)}</div></div></div>'''

E['conv_reportar'] = telefone(f'''<div class="centro" style="margin-top:12mm"><div class="selo grande2">●</div>
<div class="h2">Reportar precisa de conta</div>
<div class="p">Para a Câmara te poder responder e para ganhares pontos quando o problema for resolvido, cria uma conta gratuita.</div></div>
<div class="caixa rel">Como convidado podes ver o mapa dos ecopontos, saber onde deitar cada embalagem e consultar o ranking.{pin(1)}</div>
{btn('Criar conta', '', pin(2))}<div class="lig centro">Já tenho conta</div>''', 'Reportar')

E['conv_mapa'] = telefone(topo_mapa() + mapa('100%'), 'Mapa', extra=dialogo(f'''
<div class="h3">🔒 Precisas de uma conta</div>
<div class="p rel">Só contas registadas podem acrescentar ecopontos ao mapa, para se saber quem os adicionou.{pin(1)}</div>
<div class="acoes"><span>Agora não</span><span class="rel">Criar conta{pin(2)}</span></div>'''))

E['gestao'] = telefone(f'''<div class="voltar">← <b>Gestão de pedidos</b></div>
<div class="p">Reportes e pedidos de recolha ainda por tratar. Toca num pedido para mudar o estado e responder.</div>
<div class="tabs rel"><span class="on">Reportes</span><span>Recolhas de volumosos</span>{pin(1)}</div>
<div class="lista rel"><div><span>Caixote cheio<small>23/11/2026 · Rua Exemplo</small></span><b>Pendente</b></div>
<div><span>Nome impróprio no ranking<small>Nome: Nome Ofensivo</small></span><b>Pendente</b></div>
<div><span>Contentor danificado<small>22/11/2026 · Av. Exemplo</small></span><b>Em resolução</b></div>{pin(2)}</div>''')

E['detalhe'] = telefone(f'''<div class="voltar">← <b>Detalhe do pedido</b></div>
<div class="h3">Caixote cheio</div><div class="mini">Criado em 23/11/2026 10:15</div>
<div class="foto rel">⊠{pin(1)}</div>
<div class="p0">Contentor amarelo a transbordar.</div>
<div class="p0">📍 Localização: 40.27170, −7.49750</div>{btn('Abrir no mapa', 'out')}
{campo('Estado', 'Em resolução ▾', p=pin(2))}{campo('Resposta ao munícipe', 'Recolha agendada para amanhã.')}
{btn('Guardar', '', pin(3))}''')

# ------------------------------------------------------------------ páginas
SEC = [
 ('1', 'Entrada', [
   ('login', 'Início de sessão', 'Primeiro ecrã da app. Entrada com email, com Google ou como convidado.',
    ['Recuperação da palavra-passe por email.', 'Login federado com o Credential Manager.',
     'Modo convidado: sessão anónima, só leitura.', 'Ligação para a política de privacidade (RGPD).']),
   ('registo', 'Criar conta', 'O mesmo ecrã em modo registo, com validação de cada campo antes de falar com o servidor.',
    ['O nome é público (ranking): só letras, 3 a 24 caracteres, sem palavras reservadas nem palavrões. As regras do servidor repetem esta validação.',
     'Ao criar conta é enviado o email de confirmação.']),
 ]),
 ('1', 'Entrada', [
   ('recuperar', 'Recuperar acesso', 'Pedido do link para criar uma palavra-passe nova.',
    ['Indicador de passos (1 email · 2 abrir o link · 3 nova palavra-passe).', 'Botão com espera de 60 s antes de reenviar.',
     'Resposta genérica: não revela se o email tem conta.']),
   ('web_pp', 'Página web da nova palavra-passe', 'Aberta pelo link do email, no site da app (Firebase Hosting).',
    ['Domínio próprio da app, com a mesma identidade visual.', 'Regras verificadas enquanto se escreve.',
     'No fim, botão para voltar à app (Android).']),
 ]),
 ('2', 'Mapa', [
   ('mapa', 'Mapa dos ecopontos', 'Ecrã inicial: ecopontos do concelho da Covilhã, de três fontes (EGF, OpenStreetMap e comunidade).',
    ['Filtros por material, com a cor do contentor.', 'Leva ao ponto mais próximo com o material do filtro.',
     'Marcadores agrupados quando estão perto (toca para aproximar).', 'A minha localização, zoom e legenda.']),
   ('legenda', 'Legenda das cores', 'Explica as cores e as formas dos marcadores.',
    ['Quadrado = ponto de entrega numa loja (ex.: pilhas).', 'Círculo dividido em fatias = ecoponto com vários contentores.']),
 ]),
 ('2', 'Mapa', [
   ('ecoponto', 'Ecoponto selecionado', 'Cartão em baixo com os contentores, a distância e a origem dos dados.',
    ['Um chip por contentor, com a cor do material.', 'Rota a pé (OSRM) desenhada no mapa, com distância e tempo.',
     'Ativo só a menos de 15 m e com GPS real: +20 pontos, uma vez por ecoponto e por dia.']),
   ('loja', 'Ponto de entrega numa loja', 'Com o filtro "Pilhas" aparecem as lojas que as recebem.',
    ['Filtro ativo.', 'Categoria e fonte explicam porquê esta loja (Regulamento UE 2023/1542).']),
 ]),
 ('2', 'Mapa', [
   ('comunidade', 'Ecoponto da comunidade', 'Ecopontos acrescentados pelos utilizadores (toque longo no mapa).',
    ['Não dão pontos, para não se criarem ecopontos falsos.', 'A origem fica sempre identificada no cartão.']),
   ('semrede', 'Sem rede', 'A app continua a funcionar com os dados guardados no telemóvel (Room).',
    ['Faixa que aparece e desaparece sozinha quando a rede muda.', 'Mapa e produtos já consultados disponíveis offline.']),
 ]),
 ('3', 'Reportar', [
   ('reportar', 'Reportar ocorrência', 'Caixote cheio, contentor danificado, lixo fora do contentor…',
    ['Lista de tipos de ocorrência.', 'Fotografia obrigatória (câmara do telemóvel).',
     'Localização GPS automática.', '+10 pontos quando a Câmara marcar o reporte como resolvido.']),
   ('email', 'Email por confirmar', 'Contas sem o email confirmado não podem reportar nem ganhar pontos.',
    ['Reenvia o email de confirmação.', 'Volta a ler a conta e continua se já estiver confirmada.']),
 ]),
 ('4', 'Triagem', [
   ('triagem', 'Onde deito isto?', 'Triagem de embalagens pelo código de barras (Open Food Facts).',
    ['Leitor de códigos de barras do Google (sem permissão de câmara).', 'Código escrito à mão, com validação do dígito de controlo.',
     'Exemplos reais para experimentar.']),
   ('resultado', 'Resultado da triagem', 'Contentor certo para cada parte da embalagem.',
    ['Faixa com a cor de cada contentor.', 'Produto sem informação: ajudar a completar a base de dados aberta.',
     'Histórico local: funciona sem rede.']),
 ]),
 ('5', 'Ranking', [
   ('ranking', 'Ranking comunitário', 'Classificação por semana, mês ou desde sempre.',
    ['Privacidade: sair do ranking (o nome deixa de aparecer e não conta para as posições).',
     'Todo o concelho ou só a freguesia escolhida no perfil.', 'Tocar num nome permite denunciá-lo.']),
   ('denunciar', 'Denunciar um nome', 'Moderação dos nomes públicos.',
    ['A denúncia chega à Câmara, que pode repor o nome "Munícipe". Denunciar não dá pontos.']),
 ]),
 ('6', 'Perfil', [
   ('perfil', 'Perfil', 'Painel pessoal: pontos, nível, dias seguidos e reportes com a resposta da Câmara.',
    ['Definições.', 'Aviso enquanto o email não estiver confirmado.', 'Limites diários impostos pelo servidor.']),
   ('volumosos', 'Recolha de volumosos', 'Pedido de recolha de monos à porta de casa.',
    ['Morada e data pretendida.', 'Estado e resposta da Câmara em tempo real.']),
 ]),
 ('6', 'Perfil', [
   ('definicoes', 'Definições', 'Conta, aparência, privacidade e informação da app.',
    ['Nome público (com regras).', 'Freguesia (ranking por freguesia).',
     'RGPD: política de privacidade, exportar os dados (JSON) e apagar a conta.']),
   ('nome', 'Mudar o nome público', 'Validação na app e no servidor.',
    ['Regras explicadas antes de escrever.', 'Erro claro junto ao campo.', 'Uma mudança a cada 30 dias.']),
 ]),
 ('6', 'Perfil', [
   ('apagar', 'Apagar a conta', 'Direito ao apagamento (RGPD).',
    ['Lista tudo o que vai ser apagado.', 'Pede a palavra-passe (o Firebase exige um login recente).']),
   ('notificacao', 'Notificações', 'Avisos quando a Câmara muda o estado de um pedido, mesmo com a app fechada.',
    ['Reporte resolvido.', 'Recolha agendada.']),
 ]),
 ('7', 'Modo convidado', [
   ('conv_reportar', 'Reportar sem conta', 'O convidado vê o mapa, a triagem e o ranking.',
    ['Explica o que o convidado pode fazer.', 'Criar conta (a sessão anónima é apagada).']),
   ('conv_mapa', 'Ação que precisa de conta', 'Diálogo comum a ganhar pontos, acrescentar ecopontos e denunciar.',
    ['Motivo concreto para cada ação.', 'Leva diretamente ao registo.']),
 ]),
 ('8', 'Gestão (Câmara)', [
   ('gestao', 'Gestão de pedidos', 'Só para contas registadas como gestor na base de dados.',
    ['Separadores: reportes e recolhas.', 'Lista em tempo real, mais antigos primeiro.']),
   ('detalhe', 'Detalhe do pedido', 'O gestor muda o estado e responde ao munícipe.',
    ['Fotografia carregada só aqui (poupa dados na lista).', 'Estados possíveis do pedido.',
     'As regras só deixam mudar o estado e a resposta.']),
 ]),
]

def pagina_ecras(sec, titulo, ecras, num_pag, cont):
    blocos = ''
    for chave, nome, desc, notas in ecras:
        cont[0] += 1
        n = ''.join(f'<li><span class="pin">{i}</span>{t}</li>' for i, t in enumerate(notas, 1))
        blocos += f'''<div class="bloco">{E[chave]}<div class="notas">
<div class="num">Ecrã {cont[0]:02d}</div><h3>{nome}</h3><p>{desc}</p><ol>{n}</ol></div></div>'''
    return f'''<section class="pag"><header><span class="secn">{sec}</span><h2>{titulo}</h2>
<span class="marca">EcoSpot · Wireframes</span></header><div class="dois">{blocos}</div>
<footer><span>PDM 2026/27 · Universidade da Beira Interior</span><span>{num_pag}</span></footer></section>'''

def capa():
    return f'''<section class="pag capa"><div class="capa-txt">
<div class="logo xl">{FOLHA}</div><h1>EcoSpot</h1><div class="lema">Wireframes da aplicação Android</div>
<div class="desc">Gestão inteligente de resíduos no concelho da Covilhã: mapa dos ecopontos, triagem por código de barras, reportes à Câmara e um sistema de pontos.</div>
<div class="meta">Programação de Dispositivos Móveis · 2026/27<br>Universidade da Beira Interior<br>Versão 2 · novembro de 2026</div></div>
<div class="capa-tel">{E['mapa']}{E['triagem']}{E['ranking']}</div></section>'''

def indice(total_ecras):
    linhas = ''
    vistos = []
    pag = 4
    for sec, titulo, ecras in SEC:
        if (sec, titulo) not in [(a, b) for a, b, _ in vistos]:
            vistos.append((sec, titulo, pag))
        pag += 1
    for sec, titulo, p in vistos:
        nomes = ', '.join(n for s, t, ec in SEC if s == sec for _, n, _, _ in ec)
        linhas += f'<div class="ind"><span class="secn">{sec}</span><div><b>{titulo}</b><small>{nomes}</small></div><span class="pg">p. {p}</span></div>'
    return f'''<section class="pag"><header><h2>Índice e convenções</h2><span class="marca">EcoSpot · Wireframes</span></header>
<div class="dois"><div><h3>Índice</h3><div class="ind"><span class="secn vazio"></span><div><b>Mapa de navegação</b><small>Como se chega a cada ecrã</small></div><span class="pg">p. 3</span></div>{linhas}
<p class="nota">{total_ecras} ecrãs. Todos os nomes, emails e moradas são fictícios: o documento não contém dados pessoais.</p></div>
<div><h3>Convenções</h3><div class="conv">
<div><span class="btn">Ação</span><small>Botão principal</small></div>
<div><span class="btn out">Ação</span><small>Botão secundário</small></div>
<div><span class="btn off">Ação</span><small>Botão desativado (com o motivo por baixo)</small></div>
<div><span class="chip on"><i></i>Vidro</span><small>Filtro / chip (o ponto indica a cor do contentor)</small></div>
<div><div class="campo" style="width:40mm">Campo de texto</div><small>Campo de formulário</small></div>
<div><div class="campo mal" style="width:40mm"><em>Nome</em><b>ana123</b></div><small>Campo com erro de validação</small></div>
<div><div class="mapa" style="height:14mm;width:40mm"><span class="mk" style="left:30%;top:40%"></span><span class="mk q" style="left:60%;top:30%"></span></div><small>Área do mapa (Google Maps): círculo = contentor, quadrado = loja</small></div>
<div><span class="pin">1</span><small>Nota numerada: explicação ao lado do ecrã</small></div>
</div><h3>Princípios</h3><ul class="princ">
<li>Escala de cinzentos: a cor só aparece onde tem significado (cor do contentor).</li>
<li>Navegação inferior com 5 separadores; ações secundárias no Perfil.</li>
<li>Cada ação que precisa de conta, rede ou email confirmado explica porquê.</li>
<li>Material Design 3; tema claro e escuro (o mapa acompanha o tema).</li></ul></div></div>
<footer><span>PDM 2026/27 · Universidade da Beira Interior</span><span>2</span></footer></section>'''

def fluxo():
    def caixa(x, y, w, t, cls=''):
        return f'<g class="{cls}"><rect x="{x}" y="{y}" width="{w}" height="11" rx="3"/><text x="{x + w / 2}" y="{y + 7.2}">{t}</text></g>'
    def linha(d, tr=False):
        return f'<path d="{d}" class="{"tr" if tr else ""}" marker-end="url(#ponta)"/>'
    s = [caixa(6, 86, 36, 'Início de sessão', 'forte'),
         caixa(56, 42, 36, 'Criar conta'), caixa(56, 62, 36, 'Recuperar acesso'),
         caixa(100, 62, 42, 'Email → página web'), caixa(56, 132, 36, 'Convidado', 'tr'),
         linha('M42,91 C49,91 49,47 56,47'), linha('M42,91 C49,91 49,67 56,67'),
         linha('M42,92 C49,92 49,137 56,137', True), linha('M92,67 H100'),
         linha('M92,47 H97 V88 L110,98'), linha('M42,91 H104'), linha('M92,137 H98 V126 L104,126', True)]
    s.append('<rect x="104" y="98" width="190" height="84" rx="5" class="moldura"/><text x="108" y="104.5" class="rot">NAVEGAÇÃO INFERIOR</text>')
    abas = [('Mapa', 108), ('Reportar', 145), ('Triagem', 182), ('Ranking', 219), ('Perfil', 256)]
    filhos = {'Mapa': ['Legenda', 'Ecoponto / loja', 'Rota a pé'], 'Reportar': ['Confirmar email'],
              'Triagem': ['Resultado'], 'Ranking': ['Denunciar nome'],
              'Perfil': ['Definições', 'Volumosos', 'Gestão (Câmara)', 'Detalhe do pedido']}
    for t, x in abas:
        s.append(caixa(x, 108, 34, t, 'forte'))
        for k, f in enumerate(filhos[t]):
            y = 125 + k * 14
            s.append(caixa(x, y, 34, f))
            s.append(linha(f'M{x + 17},{y - 6 if k else 119} V{y}'))
    s.append('<rect x="186" y="6" width="108" height="76" rx="5" class="moldura"/><text x="190" y="12.5" class="rot">DEFINIÇÕES (PERFIL)</text>')
    for k, t in enumerate(['Nome público', 'Freguesia', 'Palavra-passe', 'Tema', 'Exportar dados', 'Apagar conta']):
        s.append(caixa(192 + (k % 2) * 50, 18 + (k // 2) * 20, 46, t))
    s.append(linha('M290,130 H297 V44 H294'))
    svg = (f'<svg viewBox="0 0 300 186" class="fluxo"><defs><marker id="ponta" viewBox="0 0 6 6" refX="5" refY="3" '
           f'markerWidth="5" markerHeight="5" orient="auto"><path d="M0,0 L6,3 L0,6 z"/></marker></defs>{"".join(s)}</svg>')
    return f'''<section class="pag"><header><h2>Mapa de navegação</h2><span class="marca">EcoSpot · Wireframes</span></header>
{svg}<div class="leg-fluxo"><span><i class="l1"></i>Caminho normal</span><span><i class="l2"></i>Modo convidado (só leitura)</span>
<span>A Gestão só aparece a contas registadas como gestor da Câmara.</span></div>
<footer><span>PDM 2026/27 · Universidade da Beira Interior</span><span>3</span></footer></section>'''

CSS = r'''
@page { size: A4 landscape; margin: 0; }
* { box-sizing: border-box; }
html, body { margin: 0; background: #e9e9e9; }
body { font-family: "Helvetica Neue", Helvetica, Arial, sans-serif; color: #1a1a1a; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
.pag { width: 297mm; height: 210mm; background: #fff; margin: 0 auto 6mm; padding: 10mm 12mm 8mm; position: relative; overflow: hidden; page-break-after: always; }
@media print { body { background: #fff; } .pag { margin: 0; } }
header { display: flex; align-items: center; gap: 4mm; border-bottom: .4mm solid #1a1a1a; padding-bottom: 3mm; margin-bottom: 5mm; }
header h2 { margin: 0; font-size: 7mm; letter-spacing: -.02em; }
.secn { display: inline-grid; place-items: center; width: 9mm; height: 9mm; border-radius: 50%; background: #1a1a1a; color: #fff; font-weight: 700; font-size: 4.2mm; flex: none; }
.marca { margin-left: auto; color: #777; font-size: 3.2mm; }
footer { position: absolute; left: 12mm; right: 12mm; bottom: 6mm; display: flex; justify-content: space-between; color: #888; font-size: 3mm; border-top: .2mm solid #ccc; padding-top: 2mm; }
.dois { display: grid; grid-template-columns: 1fr 1fr; gap: 10mm; }
.bloco { display: grid; grid-template-columns: 64mm 1fr; gap: 5mm; align-items: start; }
.notas .num { font-size: 3mm; font-weight: 700; letter-spacing: .1em; color: #777; text-transform: uppercase; }
.notas h3 { margin: 1mm 0 2mm; font-size: 5mm; }
.notas p { margin: 0 0 3mm; font-size: 3.3mm; color: #444; line-height: 1.4; }
.notas ol { list-style: none; margin: 0; padding: 0; display: grid; gap: 2.4mm; }
.notas li { display: grid; grid-template-columns: 6mm 1fr; font-size: 3.2mm; line-height: 1.35; align-items: start; }
.pin { display: inline-grid; place-items: center; width: 4.4mm; height: 4.4mm; border-radius: 50%; background: #e4572e; color: #fff; font: 700 2.6mm/1 Helvetica, Arial, sans-serif; flex: none; }
.rel { position: relative; }
.rel > .pin { position: absolute; right: -1.6mm; top: -2.2mm; z-index: 5; box-shadow: 0 0 0 .5mm #fff; }
.acoes .rel > .pin { right: 50%; top: -5mm; transform: translateX(50%); }
.pinfixo { position: absolute; z-index: 6; } .pinfixo .pin, .pinsolto .pin { box-shadow: 0 0 0 .5mm #fff; }

/* telefone */
.tel { width: 64mm; height: 134mm; border: .8mm solid #1a1a1a; border-radius: 7mm; padding: 1.6mm; background: #1a1a1a; }
.ecra { position: relative; height: 100%; background: #fff; border-radius: 5.4mm; overflow: hidden; display: flex; flex-direction: column; font-size: 2.55mm; line-height: 1.3; }
.sb { display: flex; justify-content: space-between; padding: 1.4mm 3.5mm .6mm; font-size: 2.2mm; font-weight: 600; color: #333; flex: none; }
.conteudo { flex: 1; padding: 1.5mm 3mm 2mm; position: relative; display: flex; flex-direction: column; gap: 1.8mm; min-height: 0; }
.nav { flex: none; display: grid; grid-template-columns: repeat(5, 1fr); border-top: .25mm solid #ddd; padding: 1.4mm 0 2.2mm; background: #fafafa; }
.ni { text-align: center; font-size: 2mm; color: #666; display: grid; justify-items: center; gap: .4mm; }
.ni i { font-style: normal; font-size: 2.8mm; width: 9mm; height: 4.2mm; display: grid; place-items: center; border-radius: 3mm; }
.ni.on { color: #111; font-weight: 700; } .ni.on i { background: #d9d9d9; }
.h2 { font-size: 4.6mm; font-weight: 700; letter-spacing: -.02em; line-height: 1.15; }
.h3 { font-size: 3.5mm; font-weight: 700; line-height: 1.2; }
.p { color: #555; } .p0 { color: #333; }
.sub { color: #555; } .sub2 { font-weight: 700; margin-top: .5mm; }
.mini { font-size: 2.1mm; color: #777; line-height: 1.3; }
.centro { text-align: center; } .dir { text-align: right; } .cinza { color: #555 !important; }
.logo { width: 11mm; height: 11mm; border-radius: 50%; background: #3a3a3a; display: grid; place-items: center; margin: 0 auto 1mm; }
.logo .svgfolha { width: 60%; height: 60%; fill: #fff; }
.svgfolha { width: 3mm; height: 3mm; fill: #333; vertical-align: -.5mm; }
.btn { display: grid; place-items: center; text-align: center; background: #2b2b2b; color: #fff; border-radius: 99mm; padding: 1.9mm 2mm; font-weight: 600; font-size: 2.5mm; }
.btn.out { background: #fff; color: #222; border: .3mm solid #888; }
.btn.off { background: #eee; color: #999; border: .3mm dashed #bbb; }
.btn.pequeno { padding: 1.2mm 2.4mm; display: inline-grid; }
.campo { border: .3mm solid #9a9a9a; border-radius: 1.8mm; padding: 1.9mm 2.2mm; color: #888; font-size: 2.5mm; }
.campo em { display: block; font-style: normal; font-size: 1.9mm; color: #666; margin-bottom: .2mm; }
.campo b { color: #222; font-weight: 500; }
.campo.mal { border: .45mm solid #b3261e; } .campo.mal em { color: #b3261e; }
.campo.olho::after { content: "◉"; float: right; color: #666; }
.erro { color: #b3261e; font-size: 2.1mm; margin-top: -1.2mm; }
.lig { text-decoration: underline; font-weight: 600; color: #333; }
.chip { display: inline-flex; align-items: center; gap: 1mm; border: .3mm solid #999; border-radius: 1.6mm; padding: .9mm 1.8mm; font-size: 2.3mm; white-space: nowrap; background: #fff; margin: 0 1mm 1mm 0; }
.chip i { width: 1.8mm; height: 1.8mm; border-radius: 50%; background: #555; }
.chip.on { background: #d6d6d6; border-color: #555; font-weight: 700; }
.chips { display: flex; flex-wrap: wrap; }
.filtros { position: absolute; top: 1mm; left: 2mm; right: 0; display: flex; overflow: hidden; z-index: 3; }
.flutua { position: absolute; z-index: 3; }
.ctrl { position: absolute; right: 2.5mm; z-index: 3; display: grid; gap: 1mm; }
.ctrl span { width: 6.2mm; height: 6.2mm; background: #fff; border: .3mm solid #999; border-radius: 1.4mm; display: grid; place-items: center; font-weight: 700; }
.conteudo:has(.mapa) { padding: 0; }
.mapa { position: relative; background: #ececec; border-radius: 0; overflow: hidden;
  background-image: linear-gradient(28deg, transparent 46%, #fff 46%, #fff 50%, transparent 50%),
                    linear-gradient(-62deg, transparent 60%, #fff 60%, #fff 63%, transparent 63%),
                    linear-gradient(95deg, transparent 30%, #fff 30%, #fff 32%, transparent 32%); }
.mk { position: absolute; width: 3.4mm; height: 3.4mm; border-radius: 50%; border: .3mm solid #fff;
  background: conic-gradient(#333 0 25%, #888 0 50%, #bbb 0 75%, #555 0); box-shadow: 0 0 0 .2mm #555; }
.mk.q { border-radius: .6mm; background: #333; }
.mk.sel { width: 5.4mm; height: 5.4mm; }
.eu { position: absolute; width: 2.2mm; height: 2.2mm; border-radius: 50%; background: #fff; border: .6mm solid #111; }
.rota { position: absolute; left: 48%; top: 33%; width: 13%; height: 20%; border-left: .8mm solid #222; border-top: .8mm solid #222; transform: skewX(-20deg); }
.folha { position: absolute; left: 1.6mm; right: 1.6mm; bottom: 12mm; background: #fff; border: .35mm solid #555; border-radius: 3.4mm; padding: 2.4mm; display: flex; flex-direction: column; gap: 1.2mm; z-index: 4; box-shadow: 0 1mm 3mm rgba(0,0,0,.18); }
.eti { font-size: 1.9mm; font-weight: 700; letter-spacing: .12em; text-transform: uppercase; color: #666; }
.duo { display: grid; grid-template-columns: 1fr 1fr; gap: 1.6mm; }
.scrim { position: absolute; inset: 0; background: rgba(0,0,0,.42); z-index: 8; display: grid; place-items: center; padding: 3mm; }
.dlg { background: #fff; border-radius: 4mm; padding: 3.4mm; width: 100%; display: flex; flex-direction: column; gap: 1.8mm; }
.acoes { display: flex; justify-content: flex-end; gap: 2.6mm; font-weight: 700; margin-top: 2.5mm; font-size: 2.3mm; white-space: nowrap; }
.leg { display: grid; gap: 1.1mm; } .leg span { display: flex; align-items: center; gap: 1.6mm; }
.leg i, .faixas i { width: 2.6mm; height: 2.6mm; border-radius: 50%; flex: none; }
.c1 { background: #f2c200; } .c2 { background: #1e63c8; } .c3 { background: #2e9e4f; } .c4 { background: #d32f2f; }
.c5 { background: #f57c00; } .c6 { background: #7b3fa0; } .c7 { background: #8d6e63; } .c8 { background: #1e3a2b; }
.leg i.q { border-radius: .5mm; background: #333; }
.foto { height: 18mm; border: .3mm solid #bbb; background: #f2f2f2; display: grid; place-items: center; color: #999; font-size: 5mm; border-radius: 1.6mm; }
.linha2 { display: flex; gap: 1.6mm; align-items: center; justify-content: space-between; }
.cresce { flex: 1; }
.lista { display: grid; } .lista > div { display: flex; justify-content: space-between; align-items: center; gap: 2mm; padding: 1.4mm 0; border-bottom: .2mm solid #e3e3e3; }
.lista small { display: block; font-size: 2mm; color: #888; } .lista b { font-size: 2.2mm; text-align: right; }
.resultado { display: flex; gap: 2mm; border: .4mm solid #444; border-radius: 2.4mm; padding: 2mm; }
.faixas { display: flex; flex-direction: column; gap: 1mm; } .faixas i { width: 1.6mm; height: 100%; border-radius: 1mm; min-height: 10mm; }
.cart { display: grid; grid-template-columns: 1fr auto; gap: .6mm 2mm; align-items: center; background: #f1f1f1; border-radius: 3mm; padding: 2.2mm; }
.cart .mini { grid-column: 1; } .cart .tog { grid-row: 1 / span 2; grid-column: 2; }
.cart.col { display: flex; flex-direction: column; gap: 1mm; border: .3mm solid #ccc; background: #fff; }
.tog { width: 8mm; height: 4.4mm; border-radius: 3mm; background: #bbb; position: relative; }
.tog.on { background: #333; } .tog::after { content: ""; position: absolute; top: .6mm; left: .6mm; width: 3.2mm; height: 3.2mm; border-radius: 50%; background: #fff; }
.tog.on::after { left: 4.2mm; }
.tabs { display: flex; justify-content: space-around; border-bottom: .25mm solid #ccc; }
.tabs span { padding: 1.2mm 1mm; color: #666; } .tabs span.on { color: #111; font-weight: 700; border-bottom: .6mm solid #111; }
.seg { display: grid; grid-auto-flow: column; grid-auto-columns: 1fr; border: .3mm solid #888; border-radius: 99mm; overflow: hidden; text-align: center; }
.seg span { padding: 1.3mm 0; font-size: 2.3mm; } .seg span.on { background: #d6d6d6; font-weight: 700; } .seg span + span { border-left: .3mm solid #888; }
.seg.pq span { padding: 1mm 0; }
.rk > div span { font-weight: 600; }
.redondo { width: 7mm; height: 7mm; border-radius: 50%; border: .3mm solid #999; display: grid; place-items: center; }
.aviso { background: #e6e6e6; border-radius: 2.4mm; padding: 1.8mm 2.2mm; font-size: 2.3mm; }
.duo2 { display: grid; grid-template-columns: 1fr 1fr; } .grande { font-size: 6mm; font-weight: 300; }
.barra { height: 1.4mm; background: #e2e2e2; border-radius: 1mm; overflow: hidden; } .barra i { display: block; height: 100%; background: #333; }
.fim { margin-top: auto; }
.voltar { font-size: 3.8mm; } .voltar b { margin-left: 1.6mm; }
.sec { font-weight: 700; font-size: 2.4mm; margin-top: .5mm; }
.grupo { border: .3mm solid #ccc; border-radius: 2.6mm; }
.dl { display: flex; gap: 2mm; align-items: center; padding: 1.5mm 2mm; border-bottom: .2mm solid #e3e3e3; }
.dl:last-child { border-bottom: 0; } .dl i { font-style: normal; color: #666; }
.dl small { display: block; font-size: 2mm; color: #777; } .verm { color: #b3261e !important; }
.selo { width: 13mm; height: 13mm; border-radius: 50%; background: #e6e6e6; display: grid; place-items: center; margin: 0 auto; font-size: 5mm; }
.selo.grande2 { width: 17mm; height: 17mm; font-size: 7mm; margin-bottom: 2mm; }
.passos { display: flex; gap: 1mm; } .passos i { flex: 1; height: 1mm; border-radius: 1mm; background: #ddd; } .passos i.on { background: #333; }
.caixa { background: #efefef; border-radius: 2.4mm; padding: 2mm; font-size: 2.3mm; color: #444; }
.url { background: #eee; border-radius: 99mm; padding: 1.2mm 2.4mm; font-size: 2.2mm; color: #444; }
.cartao { border: .3mm solid #ccc; border-radius: 4mm; padding: 2.4mm; display: flex; flex-direction: column; gap: 1.5mm; }
.regras { display: grid; grid-template-columns: 1fr 1fr; gap: .8mm; font-size: 2.2mm; }
.regras .ok::before { content: "✓ "; font-weight: 700; }
.faixa { background: #3a3a3a; color: #fff; text-align: center; font-size: 2.2mm; padding: 1.2mm 2mm; margin: -1.5mm -3mm 0; z-index: 4; }
.conteudo:has(.faixa) { padding: 1.5mm 3mm 0; }
.bloqueio { background: #4a4a4a; color: #fff; align-items: center; }
.bloqueio .sb { width: 100%; color: #fff; }
.hora { font-size: 13mm; font-weight: 200; margin-top: 8mm; } .data { font-size: 2.6mm; margin-bottom: 6mm; }
.notif { width: 56mm; background: rgba(255,255,255,.92); color: #111; border-radius: 3.4mm; padding: 2.2mm; margin-bottom: 2mm; display: grid; gap: .4mm; }
/* capa */
.capa { display: grid; grid-template-columns: 1fr 1.25fr; align-items: center; gap: 8mm; padding: 16mm; }
.capa h1 { font-size: 20mm; margin: 3mm 0 0; letter-spacing: -.04em; line-height: 1; }
.logo.xl { width: 22mm; height: 22mm; font-size: 11mm; margin: 0; }
.lema { font-size: 7mm; color: #444; margin: 2mm 0 6mm; }
.desc { font-size: 4mm; color: #555; line-height: 1.5; max-width: 105mm; }
.meta { margin-top: 10mm; padding-top: 4mm; border-top: .4mm solid #1a1a1a; font-size: 3.6mm; line-height: 1.6; }
.capa-tel { display: flex; gap: 4mm; justify-content: center; transform: scale(.92); }
.capa-tel .tel:nth-child(2) { transform: translateY(-8mm); }
.capa-tel .pin { display: none; }
/* índice */
.ind { display: grid; grid-template-columns: 10mm 1fr auto; gap: 3mm; align-items: center; padding: 2mm 0; border-bottom: .2mm solid #ddd; }
.ind .secn { width: 7mm; height: 7mm; font-size: 3.2mm; }
.secn.vazio { background: transparent; border: .4mm solid #1a1a1a; }
.ind b { font-size: 3.8mm; } .ind small { display: block; color: #666; font-size: 2.9mm; } .pg { color: #666; font-size: 3.2mm; }
.nota { color: #666; font-size: 3.2mm; margin-top: 4mm; }
h3 { margin: 0 0 3mm; font-size: 5mm; }
.conv { display: grid; gap: 2.4mm; margin-bottom: 6mm; }
.conv > div { display: grid; grid-template-columns: 44mm 1fr; align-items: center; gap: 4mm; font-size: 3.2mm; }
.conv > div > :first-child { justify-self: start; } .conv .btn { padding: 1.6mm 6mm; display: inline-grid; }
.princ { margin: 0; padding-left: 5mm; font-size: 3.3mm; line-height: 1.5; color: #333; }
/* fluxo */
.fluxo { width: 100%; height: 152mm; }
.fluxo rect { fill: #fff; stroke: #555; stroke-width: .5; }
.fluxo .forte rect { fill: #2b2b2b; stroke: #2b2b2b; } .fluxo .forte text { fill: #fff; font-weight: 700; }
.fluxo .tr rect { stroke-dasharray: 2 1.2; }
.fluxo text { font-size: 3.3px; text-anchor: middle; font-family: Helvetica, Arial, sans-serif; fill: #222; }
.fluxo .rot { text-anchor: start; font-weight: 700; font-size: 3.4px; fill: #555; letter-spacing: .3px; }
.fluxo .moldura { fill: #f5f5f5; stroke: #bbb; stroke-dasharray: 2 1.5; }
.fluxo path { stroke: #444; stroke-width: .45; fill: none; } .fluxo path.tr { stroke-dasharray: 1.6 1; }
.fluxo marker path { fill: #444; stroke: none; }
.leg-fluxo { display: flex; gap: 8mm; font-size: 3.2mm; color: #444; margin-top: 2mm; }
.leg-fluxo i { display: inline-block; width: 10mm; border-top: .5mm solid #444; vertical-align: middle; margin-right: 2mm; }
.leg-fluxo i.l2 { border-top-style: dashed; }
'''

def gerar():
    cont = [0]
    paginas = [capa(), None, fluxo()]
    for i, (sec, titulo, ecras) in enumerate(SEC):
        paginas.append(pagina_ecras(sec, titulo, ecras, i + 4, cont))
    paginas[1] = indice(cont[0])
    html = f'''<!doctype html><html lang="pt-PT"><head><meta charset="utf-8">
<title>EcoSpot — Wireframes</title><style>{CSS}</style></head><body>{''.join(paginas)}</body></html>'''
    with open(os.path.join(AQUI, 'wireframes.html'), 'w', encoding='utf-8') as f:
        f.write(html)
    print('páginas:', len(paginas), 'ecrãs:', cont[0])

if __name__ == '__main__':
    gerar()
