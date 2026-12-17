# Cineus TV — especificação (2026-12-17)

Player de IPTV próprio, feito primeiro para o projetor HY300 (Android 11, 1 GB RAM, ARM 32-bit, 1280x720 @ 240 dpi)
e agora também para celular (mesmo APK),
com o visual roxo/escuro da tela inicial "Início". Genérico: serve para qualquer conta Xtream Codes.

## Objetivos
- Rápido e leve: ~40 MB navegando, ~80–100 MB assistindo.
- Navegação 100% pelo controle remoto (setas, OK, Voltar).
- Filmes e séries em primeiro plano; TV ao vivo completa.

## Fora do escopo (v1)
Gravação, catch-up, multitela, grade completa de EPG, perfis, Chromecast, vários servidores.

## Conta
- Login Xtream: servidor (URL), usuário, senha — digitados no aparelho.
- Credenciais só em SharedPreferences privadas do app. Nunca no código nem em logs.
- Sem limite de conexões imposto pelo app.

## Telas
Menu fixo no topo: logo · Início · Filmes · Séries · Ao vivo · Busca · Config · relógio.

| Tela | Conteúdo |
|---|---|
| Login | servidor, usuário, senha, botão Entrar; valida em `player_api.php` |
| Início | destaque (último assistido, botão Continuar) + fileiras: Continuar assistindo, Favoritos, Filmes recentes, Séries recentes |
| Filmes | coluna de categorias à esquerda; grade de capas 2:3 à direita |
| Séries | igual Filmes; abre Detalhes (sinopse, temporadas, episódios) |
| Ao vivo | categorias (favoritos no topo) · canais · "agora / a seguir" |
| Busca | teclado na tela; resultados de filmes, séries e canais carregados |
| Config | conta (sair), PIN adulto (definir/alterar), formato ao vivo (HLS/TS), limpar cache, versão |
| Player | tela cheia; OK pausa; ←/→ ±10 s (VOD); ↑/↓ troca canal (ao vivo); info ao apertar OK/seta; próximo episódio automático |

Segurar OK numa capa/canal: Favoritar / Remover dos favoritos.

## Conteúdo adulto
Categorias cujo nome contém `adult`, `xxx`, `+18`, `18+`, `adulto`, `hot` (sem diferenciar maiúsculas)
ficam ocultas. Desbloqueio por PIN de 4 dígitos (padrão 0000, trocável em Config; vazio desliga) até o app ir para segundo plano. O PIN confirma sozinho ao digitar o 4º número.

## Técnica
- Java, AGP 9.5.3, Gradle 9.9.3 (em cache local), minSdk 30, ABI armeabi-v7a.
- Dependências: Media3 1.11.1 (exoplayer, exoplayer-hls), RecyclerView 1.4.0. Nada mais.
- Interface em Views clássicas, hierarquia rasa; RecyclerView reciclando capas.
- API Xtream (`player_api.php`): get_vod_categories, get_vod_streams&category_id, get_vod_info,
  get_series_categories, get_series&category_id, get_series_info, get_live_categories,
  get_live_streams&category_id, get_short_epg.
- URLs: `/movie/u/p/{id}.{ext}`, `/series/u/p/{id}.{ext}`, `/live/u/p/{id}.m3u8` (ou `.ts`).
- Rede/JSON em thread de fundo (executor de 3 threads); `android.util.JsonReader` em streaming.
- Cache JSON em disco por categoria (6 h); capas com cache em memória (LruCache 12 MB, RGB_565,
  decodificadas no tamanho do quadro) e em disco (60 MB).
- Player: buffer limitado (min 10 s / max 30 s, teto 24 MB) para caber em 1 GB.
- Progresso salvo a cada 10 s e ao sair; "assistido" quando passa de 92 %.

## Critérios de pronto (v1)
1. Entrar com a conta e ver Início com capas em < 3 s (segunda abertura < 1 s).
2. Tocar filme, episódio e canal ao vivo; retomar filme de onde parou.
3. Trocar de canal com ↑/↓ em < 2 s.
4. Categorias adultas só aparecem com PIN.
5. Memória do processo < 120 MB tocando vídeo, sem travar a navegação.

## Versão para celular (1.1)
- Um APK só. Detecta TV (leanback / `type.television` / modo TV) ou celular e adapta a tela.
- Celular: em pé; abas numa barra embaixo; categorias em "chips" roláveis; grade de 3 colunas;
  detalhes com a imagem no topo; botões principais em degradê; toque em tudo.
- Player no celular: deita sozinho, tela cheia; toque mostra/esconde os controles; barra de
  progresso arrastável; ⏪ 10s / pausa / 10s ⏩; toque duplo nas laterais volta/avança 10s;
  no ao vivo, botões de canal anterior/próximo.
- O id interno continua `br.casa.cineus` (e as preferências `cineus`) para a atualização
  manter login e progresso de quem já usava o app com o nome antigo.
- `ferramentas/servidor_teste.py`: servidor Xtream falso com títulos inventados, para testar sem conta real.

## Cineus TV (1.2)
- Novo nome, ícone (fundo transparente; ícone adaptativo no celular) e paleta Carvão/Grafite/Âmbar/Marfim/Cinza.
- Abas: Início, Filmes, Séries, Ao vivo, Biblioteca. Busca e Configurações pelos ícones do topo.
- Celular: abas com ícones embaixo; categorias num seletor; ordenar (servidor, recentes, A–Z);
  cartão "Último canal" no Ao vivo; selos de qualidade (4K/FHD/HD/SD) pelo nome do canal.
- TV: destaque com imagem larga; Ao vivo em 3 colunas com programação atual e barra de progresso;
  busca com teclado na tela; Configurações com seções na lateral.
- Configurações novas: "Próximo episódio" (liga/desliga a reprodução automática).
