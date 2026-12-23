# Etit 3.0 — assistente de voz para Android (5 até 17)

Fala com você, entende (mesmo com fala lenta, gagueira ou troca de letras) e faz coisas no celular:
abrir/fechar apps, sites, pastas, fotos, vídeos, música, ligar, mandar WhatsApp/SMS/e-mail de verdade,
agenda, alarme, timer, lanterna, volume, navegação, configurações, ler a tela em voz alta e operar
qualquer app (tocar, digitar, rolar) sozinha.

## IMPORTANTE na primeira atualização
Esta versão usa uma chave de assinatura fixa. Se você já tem o "Jarvis" instalado, **desinstale uma vez**
antes de instalar a Etit. Daqui para frente, as próximas versões instalam por cima sem perder nada.

## Gerar o APK pelo GitHub (Termux)

    termux-setup-storage
    pkg install git unzip -y
    cp ~/storage/downloads/Jarvis-Android.zip ~ && cd ~
    rm -rf Jarvis-Android && unzip Jarvis-Android.zip && cd Jarvis-Android
    git init && git add -A && git commit -m "etit"
    git branch -M main
    git remote add origin https://github.com/SEU_USUARIO/jarvis.git
    git push -u origin main --force

Aba **Actions** > "Build APK" (~5 min) > baixe o `.apk` em **Releases** (ou no artefato "Jarvis-APK").

## Primeiro uso
1. Abra o app e permita Microfone, Contatos, Telefone e Notificações.
2. ⚙ > cole a chave (Groq: console.groq.com/keys | Gemini: aistudio.google.com/apikey).
3. Toque em "Testar conexão com a IA". Se der erro de modelo, use "Escolher na lista de modelos".
4. Ative: "Permitir exibir sobre outros apps" (botão flutuante) e "Ativar acessibilidade da Etit"
   (mandar mensagem, tocar/digitar em outros apps, fechar apps). No Android 13+, se o item estiver cinza:
   Configurações > Apps > Etit > ⋮ > "Permitir configurações restritas".
5. Desative a otimização de bateria para a Etit.

## Como usar
- Toque no orbe e fale; toque de novo para enviar na hora. Ou diga "Etit, ..." com o app em segundo plano.
- Botão flutuante (com o app em segundo plano): verde = ouvindo; um toque desliga (microfone livre, vermelho);
  outro toque liga e já escuta um comando. Arraste para mudar de lugar. Também há o botão na notificação.
- Ligar, mandar mensagem, enviar, pagar, apagar: a Etit pergunta e espera "sim" ou "não".
- Diga "quando eu falar zap, abre o WhatsApp" que ela aprende apelidos.

## Novidades da versão 3
- **Mensagens por voz:** a Etit lê as mensagens do WhatsApp (e Telegram/SMS) em voz alta e responde pela
  notificação, sem abrir o app. Ative em ⚙ > "Mensagens e emergência" e dê acesso às notificações.
  Comandos: "ler minhas mensagens", "responde para a Maria que já estou chegando".
- **Aprende com você:** diga "eu disse abrir, não abri" ou "quando eu falar zap é WhatsApp" e ela guarda.
- **Rotinas:** "cria a rotina modo dormir: abaixa o volume e abre o alarme". Depois basta dizer "modo dormir".
- **Atalhos:** botão no painel rápido (Android 7+: edite os atalhos e arraste "Etit") e widget na tela inicial.
- **Emergência:** configure um contato e uma frase (padrão "socorro etit"). Ao ouvir, ela manda SMS com a
  localização e liga. Segure o botão 🆘 no app para o mesmo. Teste com cuidado: envia de verdade.
- **Mais confiável:** a Etit só diz "enviada" quando conseguiu tocar em Enviar e conferiu; senão avisa.
  Números sem código usam o código do país de ⚙ (258 = Moçambique).
- **Sem internet:** lanterna, volume, abrir/fechar apps, horas, data, rotinas e atalhos funcionam offline.

## Privacidade
Seu áudio e o texto/tela que a Etit precisa entender vão para a IA que você escolheu (Groq ou Gemini),
com a sua chave. Nada é enviado a outro servidor. Ela nunca digita senhas.

## Limites do Android
- Wi-Fi/Bluetooth/dados: no Android 10+ só dá para abrir a tela correspondente.
- Apps que bloqueiam leitura de tela (bancos, alguns apps de vídeo) não podem ser operados.
- O ícone de microfone ativo na barra de status é do Android e aparece enquanto a Etit está ligada.
