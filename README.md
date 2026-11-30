# Cobblemon AutoFarm 0.2.1-alpha

**Projeto-fonte de integração experimental — não compilado com Fabric Loom nem testado no jogo.** Não é um JAR instalável. O código foi escrito usando os nomes e assinaturas extraídos via `javap` do JAR de Cobblemon 1.8.4 fornecido pelo usuário. Os testes Java independentes foram executados; a compatibilidade real com Minecraft, RCT e outros mixins ainda deve ser validada. Não usar em servidor sem autorização.

## Ambiente alvo
- Minecraft 1.21.1, Java 21, Fabric Loader 0.19.5, Fabric API 0.116.18+1.21.1.
- Cobblemon 1.8.4+1.21.1; Fabric Language Kotlin 1.14.2+kotlin.2.4.21.
- RCT 0.19.2-beta/RCT API 0.16.2-beta; PlayerXP 1.1.2+1.21.1.
- Loom 1.9.2, Yarn 1.21.1+build.3, Gradle 8.12.1 são ferramentas de compilação, não alterações no modpack.

## Compilação Windows
1. Extraia este ZIP para uma pasta simples, por exemplo `C:\Projetos\Cobblemon-AutoFarm`.
2. Instale um JDK 21 (não apenas runtime) se ainda não tiver, e confira `java -version`, `javac -version` e `JAVA_HOME`.
3. Copie o JAR original do Cobblemon para `libs/` sem renomear. Alternativamente passe `-CobblemonJar 'C:\...\mods\Cobblemon-fabric-1.8.4+1.21.1.jar'` ao script.
4. Abra o PowerShell na pasta extraída. Execute `powershell -NoProfile -ExecutionPolicy Bypass -File .\Build.ps1`. A primeira execução precisa de internet; o script obtém o Gradle oficial, valida SHA256 e gera o wrapper antes de executar o build. O parâmetro Bypass é apenas para o processo iniciado.
5. Se compilado com sucesso, use `build/libs/cobblemon-autofarm-0.2.1-alpha.jar`, não o `-sources.jar`. Faça backup da instância, coloque-o em `mods` **apenas no cliente**. Nenhum JAR extra deve ser instalado no servidor. Se houver erro, envie a saída do build e não tente instalar um JAR parcial.

## Utilização pretendida
F7 mirando em um treinador Cobblemon/RCT para selecioná-lo; F8 abre menu; F9 interrompe a tarefa, inclusive em telas (atalho de teclado). As teclas são configuráveis no menu de controles. Posicione-se perto do treinador, sem Shift, preferencialmente com mão vazia. No menu selecione XP Pokémon, XP jogador ou EVs. Clique no slot para escolher um Pokémon da party. As metas de nível 0 significam sem meta. XP simultâneo requer que ambas as metas positivas sejam satisfeitas. No modo EV, cada campo 0 desativa o atributo; metas representam EV final, não EV adicional. Comece com um Pokémon sem item segurado. O raio de busca é limitado ao alcance de desafio permitido; não há movimento automático. START fecha o menu. Para consultar o progresso abra F8 entre batalhas; abrir o menu impede interações enquanto está aberto. STOP ou F9 interrompem ações futuras, não encerram uma batalha no servidor.

## Comportamento e limites
- Usa interação normal com entidade para RCT e `BattleChallengePacket` para selvagens, como o atalho original do Cobblemon. Seleção de golpes pelo próprio `BattleGUI.selectAction` ou, com a GUI fechada, pela mesma sequência `SingleActionRequest.setResponse` + `ClientBattle.checkForFinishedChoosing`, somente quando há pedido aberto.
- Batalhas individuais somente. Sem PvP/co-op, formas competitivas especiais, cura automática, uso de itens, ataques de status, ou pathfinding. Trocas obrigatórias no modo XP quando houver opção aparentemente válida no pedido do servidor; no modo EV, solicita recuperação para preservar o Pokémon escolhido.
- RCT pode usar IDs de ator próprios. O código aceita UUID do alvo ou nome correspondente em uma batalha individual contra NPC após interação; homônimos podem causar ambiguidade. Validação real com os JARs de RCT e no servidor ainda necessária. Cooldown padrão 15 segundos (configurável na tela XP), não contorna restrições.
- EVs: rendimento lido de `FormData.getEvYield()` e progresso da party. A seleção exclui ganhos base indesejados e ganhos acima da meta; limite 252/510 confirmado no bytecode. Não é garantia contra alterações server-side, buffs ou efeitos de outros mods. Sem item segurado no Pokémon escolhido; outros membros podem ganhar XP/EV conforme as regras do servidor. Se detectar EV indesejado no escolhido, para. Não trata NPCs de EV nem deslocamento automático.
- A estratégia considera poder, precisão, STAB e tipos da forma disponível. Não prevê habilidades, terastalização, condições de campo, golpes especiais ou dano real. Se não encontrar golpe ofensivo válido, aguarda sincronização; esgotado o limite, solicita desistência. O servidor é autoridade.
- O resultado é observado em `BattleMessagePacket` usando chaves de tradução verificadas no JAR. Se o nome não identificar um lado inequivocamente ou a mensagem não estiver disponível, para sem contar vitória. Mixins de observação não cancelam/modificam pacotes. Após derrota normal, para. Após falha de escolha, aplica recuperação limitada conforme abaixo. Limite de três batalhas sem ganho, 15 s por tentativa de início, 60 s de busca, 10 min de batalha. Não há teleporte, evasão de anticheat nem automação de interface RCT customizada.
- A GUI guarda configuração apenas em memória. Estatísticas são do Pokémon selecionado e do XP total sincronizado do jogador; evolução/trocas/EXP Share e modificações externas podem afetar os valores. Não são métricas de recompensa isoladas. A escolha do slot não altera a ordem da equipe do servidor em batalhas NPC; o jogador deve preparar sua party.
- F8 abre somente fora de outras telas. O AutoFarm pode selecionar ações com a GUI de batalha minimizada, quando o servidor solicita uma ação e não há outra tela aberta. Não use sessões sem supervisão antes de testar.

## Testes efetuados
`TESTS.txt` registra 11 verificações do núcleo **anterior** (mantido em `tests/core`, não ligado ao cliente) e seis da classe TypeScore **usada nesta versão**, mais testes da RecoveryPolicy. Nenhum teste de integração ou compilação Loom foi executado. A rede do ambiente de geração não resolve maven.fabricmc.net, e Gradle não está instalado. Build.ps1 não foi executado em Windows.

Reproduzir testes independentes: `javac -d test-out tests/core/*.java src/main/java/autofarm/TypeScore.java src/main/java/autofarm/RecoveryPolicy.java` e `java -cp test-out autofarm.EngineTest` e `java -cp test-out autofarm.TypeScoreTest` e `java -cp test-out autofarm.RecoveryPolicyTest`.

## Roteiro de teste no jogo
1. Testar primeiro em um mundo local/servidor autorizado com backup. Verificar inicialização e F7/F8/F9 sem erros no log.
2. Selecionar treinador que aceite revanche e um Pokémon saudável, com ataques ofensivos e PP. Iniciar XP Pokémon, confirmar que apenas uma ação é enviada por turno e conferir o resultado no painel.
3. Confirmar diferença de XP e nível do jogador com PlayerXP após batalha. Verificar modo simultâneo e parada por meta.
4. Testar F9 durante batalha, derrota, perda de alvo, cooldown e desconexão. Não deve enviar novas escolhas após parar.
5. Testar EV com meta baixa, sem item segurado, em Pokémon conhecido por um único atributo. Comparar EV antes/depois com a tela de resumo; confirmar que alvos inadequados não são desafiados.
6. Se houver falha, enviar latest.log contendo linhas `[AutoFarm]` ou `Cobblemon AutoFarm`, mensagem de erro e, se disponível, o log de batalha. Não enviar credenciais.

## Referências e licença
Código novo; sem copiar fonte de projetos de terceiros. Cobblemon MPL-2.0, dependência externa fornecida pelo usuário. Fabric, Kotlin e outros mods permanecem dependências externas com suas licenças próprias. Consulte `API-AUDIT.txt` para assinaturas verificadas. A tabela de tipos é uma implementação própria da tabela convencional de 18 tipos.

## Recuperação 0.2.1-alpha
- Cada início tem no máximo 3 interações reais, aguardando 15 segundos pela batalha e o intervalo configurado antes de tentar novamente. Após 3 falhas, reinicia o ciclo mantendo meta, NPC e estatísticas; espera progressiva 2x, 4x e 8x, limitada a 300 segundos. Máximo de 3 reinícios consecutivos; uma vitória confirmada restaura o orçamento. O atraso inicial permanece curto: o valor real de cooldown não é sincronizado pelo RCT. O AutoFarm observa a fala nova do treinador selecionado durante a espera (quando disponível) e dobra o intervalo seguinte para cooldown/ocupado. A fala pode ser pública ou personalizada; não comprova disponibilidade nem duração, e a ausência de mensagem mantém a espera padrão.
- Ataques: só envia quando `mustChoose` e há pedido não respondido. Até 3 envios com mesma assinatura observável, ou 3 verificações de 15 segundos sem avanço. A assinatura inclui Pokémon, HP, PP, condições e golpes. Não reenvia comandos já respondidos. Se houver rejeição explícita, tenta outro golpe válido quando disponível. Uma troca temporária do adversário não encerra o farm.
- Após esgotar o limite, solicita desistência (NPC) ou fuga (selvagem) usando a ação nativa, quando há pedido válido do servidor. Aguarda até 30 segundos pela confirmação de encerramento. Se não puder desistir ou o servidor recusar, para e pede controle manual. Não limpa o estado de batalha do Cobblemon nem força revanche.
- F9/STOP não provocam desistência e não deixam recuperação pendente. Uma derrota natural, desconexão, morte, ausência de Pokémon apto ou regras do servidor continuam sendo condições de parada.
- Esta versão não contém JAR de Cobblemon, caches ou Gradle Wrapper gerado. Para atualizar projeto já compilado, sobreponha os arquivos do ZIP preservando `libs/`, `.build-tools/`, `gradle/`, `gradlew.bat` e `.git/`. Rode `.\gradlew.bat build`; substitua o JAR antigo, não mantenha duas versões do mod.
- Testar: Charizard -> Pikachu -> próximo Pokémon do Ash com a tela de batalha aberta e minimizada; verificar que uma ação só é enviada uma vez por pedido, que uma recusa gera nova tentativa legítima, que F9 interrompe e que o NPC em cooldown não recebe interações rápidas.
