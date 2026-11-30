# Cobblemon AutoFarm 0.2.4-alpha — Selvagens (experimental)

Atualização cumulativa sobre 0.2.1–0.2.3. Inclui cura Smartphone e modo contínuo. Não substitui .gitignore, gradle.properties, wrapper ou libs. Faça backup/commit de mudanças locais antes de extrair.

## Uso
- Feche o Minecraft. Extraia na raiz do projeto, compile com `.\gradlew.bat build`.
- Dependências locais existentes: Cobblemon-fabric-1.8.4+1.21.1.jar e cobblemon_smartphone-fabric-2.0.2.jar em libs.
- Instale somente build/libs/cobblemon-autofarm-0.2.4-alpha.jar (não sources.jar). Retire a versão anterior.
- F8 > Selvagens: selecione Pokémon, raio de 8–48 blocos a partir do START, tipo de Pokébola e Cura automática. F9 interrompe movimento e novas ações.
- Capturar comuns NÃO: batalha contra comuns; captura shinies detectados. SIM: tenta capturar também os comuns (em vez de batalhar). Auto seleciona a primeira bola disponível no inventário, exceto Master Ball; escolha explícita permite Master Ball.
- Inicie em área plana, livre de obstáculos, com bolas no inventário e celular carregado. Teste em mundo autorizado.
- Usa as teclas normais, o desafio oficial do Cobblemon e o lançamento normal de Pokébola. Não teleporta, não altera recompensas nem remove NPCs. Cura apenas fora de batalha.
- Sem limite total de vitórias; falhas sucessivas ainda podem interromper a sessão. A captura aguarda mensagem traduzível do Cobblemon; retenta até três lançamentos após quebra confirmada. Se a bola errar sem mensagem, para por segurança. Shinies detectados nunca são escolhidos para ataque; se detectados após entrar na batalha, para para captura manual.

## Limitações
- Sem navegação avançada, salto, travessia de cavernas/água ou busca de caminhos; apenas movimento em terreno aberto com verificações locais. Não garante evitar todos os riscos.
- Não implementa integração interna com Sophisticated Backpacks: não seleciona mochila no menu, não lê suas bolas e não transfere loot do inventário. Solução provisória: configure Pickup Upgrade em uma mochila desejada e filtros; mantenha bolas no inventário. Coleta depende de alcançar drops naturalmente, não há perseguição de itens nesta versão. Necessários os JARs exatos de sophisticatedbackpacks 3.23.4.3.106 e sophisticatedcore 1.2.9.21.168 para validar a próxima etapa.
- Captura é tentativa por lançamento físico e depende do servidor, geometria, latência e permissões; não garante resultado ou detecção de todo shiny. Contador de captura depende da mensagem recebida.
- Código Fabric não compilado nem testado no Minecraft neste ambiente. APIs Cobblemon verificadas no JAR enviado (PokeBallItem, PokemonEntity, Pokemon.getShiny, PokemonProperties.getShiny, BattleChallengePacket e traduções de captura); integração vanilla permanece a validar.

## Testes executados
Java 21: HuntPolicy 12; ProgressPolicy 12 (10.000 batalhas simuladas); RecoveryPolicy 15; HealingPolicy 17; TypeScore 6; Engine 11. Total 73 verificações independentes. Não representam teste de navegação ou captura real.
