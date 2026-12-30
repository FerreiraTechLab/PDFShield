# Changelog

Todas as mudanças relevantes do PDF Shield serão documentadas neste arquivo.

## [1.7.0] - 2026-12-30

### Novidades
- Limpeza automática configurável: no menu da Área Salva, escolha em quanto tempo o texto copiado é apagado (de 15 segundos a 5 minutos) ou desative a limpeza. O padrão continua sendo 45 segundos.
- Ao copiar um texto, o app avisa em quanto tempo a área de transferência será limpa e oferece o botão "Limpar agora".

### Observações
- O Android pode levar até 5 segundos a mais do que o tempo escolhido para fazer a limpeza.

## [1.6.3] - 2026-12-30

### Segurança
- O texto copiado da Área Salva agora é apagado da área de transferência cerca de 45 segundos depois, mesmo com o app fechado. Antes, sair da tela cancelava a limpeza.
- No Android 13 ou superior, o conteúdo copiado não aparece na prévia de cópia do sistema.

### Observações
- No Android 10 ou superior, se você sair do app e copiar outra coisa antes da limpeza, esse outro texto também é apagado.

## [1.6.2] - 2026-12-30

### Melhorias
- Ao importar um PDF com um nome que já existe no cofre, ou dois com o mesmo nome de uma só vez, o app agora pergunta o que fazer: renomear (por exemplo, para "arquivo (2).pdf"), substituir ou pular.
- Ao pular, o arquivo original não é apagado.
- O app avisa quando nenhum PDF foi importado.

## [1.6.1] - 2026-12-30

### Destaques
- Corrigida uma falha que podia causar a perda de um PDF durante a importação.
- Bloqueio por tentativas de PIN agora vale em todo o aplicativo.
- Novo ícone.

### Segurança
- O bloqueio temporário após 5 PINs incorretos passa a valer também ao ativar a biometria e ao confirmar ações protegidas, como excluir e fazer backup. O tempo restante é exibido na tela.
- O nome original dos PDFs não fica mais salvo em texto puro no banco de dados. Os nomes gravados por versões anteriores são apagados na atualização.
- As cópias temporárias sem criptografia são apagadas também quando a importação é cancelada ou falha.

### Correção de bugs
- Importar de uma só vez dois PDFs com o mesmo nome podia apagar um deles definitivamente. Agora os dois são mantidos, e o segundo recebe o nome "arquivo (2).pdf".
- Se o app fosse encerrado durante a migração de PDFs de versões antigas, um arquivo podia ficar inacessível. Agora a migração continua de onde parou.
- Os botões de apagar dígito e de biometria estavam invisíveis no teclado do PIN.
- O menu lateral mostrava a versão errada do aplicativo.

### Interface
- Novo ícone: um escudo com um documento e um cadeado, com suporte aos ícones temáticos do Android 13 ou superior.

### Qualidade e manutenção
- Novos testes automáticos para importação, bloqueio do PIN e migração de dados.
- Corrigidos os testes antigos que falhavam.
- Capturas de tela do aplicativo adicionadas em `docs/screenshots`.
- Adicionado `.gitignore`, e arquivos gerados localmente removidos do repositório.

### Observações
- Instale por cima da versão atual, sem desinstalar. Desinstalar o app apaga os PDFs e as notas guardados nele.

## [1.6.0] - 2026-07-25

### Destaques
- Nova Área Salva, para guardar notas, links e outros textos com criptografia.
- Nova tela inicial, com acesso aos PDFs e à Área Salva e a quantidade de itens em cada um.
- A chave que protege os arquivos agora depende do PIN ou da biometria.

### Área Salva
- Notas simples e notas longas, com editor em tela cheia.
- Busca, cópia, edição e exclusão de textos.
- Importação e exportação em arquivo .txt. O arquivo exportado não é criptografado, e o app avisa antes de gerá-lo.
- Opção de salvar um texto que esteja na área de transferência.
- PIN ou biometria exigidos para abrir o editor, salvar notas longas, excluir e exportar.
- A área de transferência é limpa 45 segundos após copiar um texto, se a tela continuar aberta.

### Segurança
- Os PDFs passam a usar uma chave liberada somente após o login. Os arquivos de versões anteriores são convertidos automaticamente.
- Os nomes dos PDFs são criptografados no banco de dados, e os arquivos no armazenamento recebem nomes aleatórios.
- Bloqueio temporário após 5 PINs incorretos na tela de login, com espera maior a cada novo erro.
- O backup não deixa mais cópias sem criptografia na pasta Documentos: os PDFs são entregues pela tela de compartilhamento do Android.
- Corrigidas as regras que excluem o banco de dados do backup automático do Android.
- Os campos de busca pedem ao teclado que não aprenda com o que é digitado.

### Interface
- Busca na lista de PDFs.
- Menu em cada PDF para fazer backup ou remover.
- Opção "Sair do Aplicativo" no menu lateral.
- Melhorias no tema escuro e na leitura dos menus.

### Desempenho e manutenção
- Criptografia e descriptografia com buffers maiores, incluídas desde a 1.5.3.
- Tarefas em segundo plano reescritas para substituir o AsyncTask.
- Remoção de código sem uso.

## [1.5] - Estavel

### Destaques
- Endurecimento geral de seguranca do aplicativo.
- Fluxo de autenticacao mais consistente com PIN e biometria.
- Melhor compatibilidade de instalacao entre builds debug e release.

### Seguranca
- O PIN deixou de ser armazenado em texto puro e passou a usar hash com salt via PBKDF2.
- Validacao do PIN padronizada por comparacao de hash derivado.
- Migracao automatica e proativa de PINs legados para o novo formato seguro.
- Deteccao de invalidacao biometrica quando ha mudanca no cadastro do dispositivo.
- Desativacao automatica da biometria quando a chave vinculada ao hardware deixa de ser valida.
- Bloqueio de captura de tela mantido nas telas sensiveis.
- Exclusao segura reforcada para arquivos temporarios e PDFs removidos.

### Privacidade e armazenamento
- Reducao das permissoes para o minimo necessario.
- Ajuste no pedido de permissao para evitar falso aviso de negacao ao abrir o app.
- Desabilitacao efetiva de backup em nuvem e transferencia automatica de dados sensiveis entre dispositivos.
- Separacao correta entre build debug e release para evitar conflitos de instalacao.
- FileProvider ajustado para usar authority dinamica por variante do app.

### Correcao de bugs
- Corrigido conflito de pacote na instalacao simultanea entre versao instalada e build de desenvolvimento.
- Corrigido conflito de provider durante instalacao do APK debug.
- Corrigido fluxo de abertura/importacao de PDFs quando a permissao ainda nao foi concedida.
- Corrigidos pontos de logging inseguro com substituicao de stack traces expostos.

### Qualidade e manutencao
- Logging centralizado com sanitizacao para evitar exposicao de caminhos, hashes e dados sensiveis.
- Configuracao de minificacao e obfuscacao fortalecida para release.
- Remocao de codigo obsoleto e limpeza de componentes sem uso.
- Inclusao de testes unitarios e de integracao para PIN, biometria, criptografia e fluxo de login.

### Observacoes
- Builds de release devem continuar usando a mesma keystore para permitir atualizacoes sobre versoes ja instaladas.
- O build debug utiliza identificacao separada para coexistir com a versao instalada sem conflito.