# Rotina de Ofertas (versão 0.1, ainda não compilada nem testada)

## Gerar o APK
- GitHub: envie o conteúdo desta pasta (inclusive .github) para um repositório, abra Actions > APK e baixe o artefato "apk".
- Android Studio: abra a pasta, use JDK 17 e Gradle 8.9 (o wrapper não está incluído) e rode Build > Build APK.

## No celular Samsung
Permita notificações e alarmes exatos. Em Bateria do app, escolha "Sem restrições".

## Roteiro de teste
1. Crie uma rotina para daqui a 2 minutos, com repetição de 10.
2. Feche o app e confira a notificação e a repetição.
3. Teste Adiar e Concluído.
4. Reinicie o celular e confira o próximo horário.

## Limites
- Sem login, compartilhamento ou Firebase.
- Horários que passam com o celular desligado não são recuperados.
- Pendências com mais de 24 h viram "Não concluída".
- O Android 14+ permite deslizar a notificação; ela volta no próximo intervalo.
- Com o celular em repouso, o Android pode atrasar alarmes muito próximos.
