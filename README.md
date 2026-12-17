# Cine-TV

**Cineus TV**: player de IPTV leve para **Android TV / projetores e celular**, no mesmo APK.
Visual escuro com detalhes em âmbar (paleta: Carvão `#10100F`, Grafite `#1D1D1A`, Âmbar `#D8B77D`,
Marfim `#EDE9E0`, Cinza `#898780`). Ícone e marca em `docs/marca/`.
Funciona com qualquer conta **Xtream Codes** (servidor, usuário e senha digitados no próprio aparelho).

- Filmes, séries (temporadas, próximo episódio automático) e TV ao vivo com EPG curto.
- Início com destaque, "Continuar assistindo", Biblioteca (favoritos) e busca em tudo
  (na TV, com teclado na tela para o controle remoto).
- Conteúdo adulto escondido atrás de PIN (padrão `0000`, troque em **Configurações**).
- Feito para aparelhos fracos: Java puro + ExoPlayer (Media3), APK de ~1 MB, abre em ~0,5 s num projetor de 1 GB.
- TV: navegação toda pelo controle remoto. Celular: tela em pé, abas embaixo, player com toque
  (arrastar a barra, toque duplo para voltar/avançar 10 s).

> O app não vem com lista nem conta: é só o player. Use com um serviço que você tem direito de usar.

## Compilar

Precisa do **JDK 17** e do **Android SDK** (plataforma 36).

```powershell
.\gradlew.bat assembleRelease
```

O APK sai em `app/build/outputs/apk/release/app-release.apk`.

### Assinatura

Por padrão o release é assinado com a chave em `../launcher/assinatura/inicio.jks` (senha em `senha.txt`
na mesma pasta), fora do repositório. Se ela não existir, usa a chave de debug (bom só para testar).
Para usar outra chave, crie `assinatura.properties` na raiz (ele fica fora do Git):

```properties
storeFile=caminho/para/sua-chave.jks
keyAlias=seu-apelido
passwordFile=caminho/para/arquivo-com-a-senha.txt
```

Use sempre a mesma chave: o Android só aceita atualizar por cima um APK assinado pela mesma chave.

## Testar sem conta

`ferramentas/servidor_teste.py` sobe um servidor Xtream falso com títulos inventados, capas e um vídeo de teste
(precisa de Python + Pillow; o vídeo usa o `ffmpeg`, se houver).

```powershell
python ferramentas/servidor_teste.py
```

No emulador: servidor `http://10.0.2.2:8099`, usuário `teste`, senha `teste123`.

Para ver o visual de **TV** num celular ou emulador (sem projetor por perto):

```powershell
adb shell setprop debug.cineus.tv 1
```

Feche e abra o app. Para voltar ao visual de celular, use `0` no lugar de `1`.

## Estrutura

| Arquivo | O que faz |
|---|---|
| `Xtream.java` | API Xtream, cache em disco, limpeza dos nomes de categorias e títulos |
| `MainActivity.java` / `Pages.java` | Abas Início, Filmes, Séries, Ao vivo, Biblioteca, Busca e Configurações |
| `DetailsActivity.java` | Detalhes de filme/série, temporadas e episódios |
| `PlayerActivity.java` | Player (VOD e ao vivo, troca de canal, controles de toque) |
| `Ui.java` | Estilo, detecção TV/celular, PIN |
| `Store.java` | Conta, progresso, favoritos (SharedPreferences privadas) |

Mais detalhes em [docs/especificacao.md](docs/especificacao.md).
