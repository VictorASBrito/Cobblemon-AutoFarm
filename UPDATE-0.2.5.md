# AutoFarm 0.2.5-alpha — Rotação automática de treinadores

Base: feature/smartphone-healing (0.2.4-alpha). Use em mundos/servidores autorizados. Nenhuma configuração do servidor é alterada.

## Uso
1. Compile com JDK 21 e os JARs originais do Cobblemon e Smartphone em libs: `.\gradlew.bat build`.
2. Substitua o JAR antigo por `build/libs/cobblemon-autofarm-0.2.5-alpha.jar` somente após build bem-sucedido.
3. Mire no treinador Cobblemon/RCT e pressione F7. F8 > XP Pokémon ou XP jogador (ou simultâneo).
4. Configure Raio de busca NPC (8–64 blocos, padrão 32) e Espera mínima por treinador (padrão 15 s). Use meta 0 para farm contínuo.
5. START. F9 interrompe novas interações e libera o movimento automático.

## Fluxo
- A seleção inicial guarda nome exato, ID do tipo de entidade e UUID. Somente entidades vivas com nome e tipo idênticos dentro da esfera centrada na posição atual do jogador são candidatas.
- Após vitória confirmada, aguarda 5 segundos pela recompensa e mantém o UUID derrotado temporariamente indisponível pelo intervalo configurado. Procura outro UUID, priorizando os que podem ser alcançados/interagidos, depois distância. O anterior pode ser escolhido novamente após o intervalo se não houver alternativa melhor.
- Aproximação em linha reta com teclas normais, verificando terreno carregado, suporte, colisão, fluidos e alguns perigos. Sem salto, teleporte, pathfinding ou travessia de paredes. Se bloquear, adia o candidato e procura outro. A busca tem limite de aproximadamente 60 segundos por ciclo.
- Mantém a lógica de batalha, cura, progressão e recuperação anterior. Uma tentativa sem resposta permanece presa ao UUID original. Se houver uma nova fala observada de RCT indicando busy/cooldown, após o timeout de 15 s adia aquele UUID por pelo menos 60 s e aguarda antes de buscar outro. Limites de tentativas e reinícios continuam válidos.
- O servidor é autoridade: NPCs homônimos podem compartilhar cooldown ou restrições; a rotação não altera nem garante disponibilidade. A fala observada pode ser pública. Para RCT que não expõe UUID do ator igual ao da entidade, permanece a validação anterior por nome; respostas tardias homônimas podem ser ambíguas.
- Somente entidades já carregadas pelo cliente são conhecidas. Não há exploração cega. O farm para quando não há caminho seguro ou alvo acessível durante o prazo.
- O raio e a seleção são mantidos em memória; não há persistência nesta versão. Modos de EV e Selvagens não recebem a rotação de NPCs.

## Validação
Testes unitários da nova NpcRotationPolicy: 18 verificações aprovadas em Java 21 com cópia local dos dois arquivos-fonte. Isso não testa a seleção de entidades reais, movimentação ou integração Fabric/Loom.

Para reproduzir:
```powershell
javac --release 21 -encoding UTF-8 -d test-out src/main/java/autofarm/NpcRotationPolicy.java tests/core/NpcRotationPolicyTest.java
java -cp test-out autofarm.NpcRotationPolicyTest
```

Teste no jogo:
- Dois treinadores homônimos em terreno plano, com UUIDs distintos, e um terceiro com nome semelhante.
- Derrote o primeiro; verifique busca, aproximação e desafio do segundo.
- Confirme que outro tipo de entidade/nome diferente não é selecionado.
- Teste o raio, ausência de NPC, cooldown global, obstáculo, baixa bateria e F9 durante deslocamento.
- Envie latest.log com mensagens Cobblemon AutoFarm se houver erro.
- Compilação Fabric/Loom e teste em jogo permanecem pendentes; não há JAR novo validado.
