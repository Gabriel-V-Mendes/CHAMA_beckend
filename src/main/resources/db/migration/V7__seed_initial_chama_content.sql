-- Carga inicial do conteúdo institucional e dos quizzes oficiais do CHAMA
-- Espelha os dados exibidos nas páginas /, /apoio, /faq, /quizzes e /privacidade do front-end.

-- 1. Parceiros oficiais (rodapé da Home)
INSERT INTO partners (id, slug, name, logo_url, website_url, display_order, is_active) VALUES
    ('10000000-0000-4000-8000-000000000001', 'umespa', 'UMESPA', '/logos/umespa-placeholder.svg', NULL, 1, TRUE),
    ('10000000-0000-4000-8000-000000000002', 'ubes', 'UBES', '/logos/ubes-placeholder.svg', NULL, 2, TRUE),
    ('10000000-0000-4000-8000-000000000003', 'geracao-caldeira', 'Geração Caldeira', '/logos/geracao-caldeira-placeholder.svg', NULL, 3, TRUE);

-- 2. Histórias / Depoimentos (Home)
INSERT INTO stories (id, student_name, origin, quote, avatar_url, display_order, is_published) VALUES
    ('20000000-0000-4000-8000-000000000001', 'Ana Clara', 'E.E.E.M. Prof. Julio Grau', 'Eu achava que tecnologia era só para quem já sabia programar. No ideathon montei meu primeiro protótipo em equipe.', '/placeholders/student-avatar.svg', 1, TRUE),
    ('20000000-0000-4000-8000-000000000002', 'Lucas Mendes', 'Geração Caldeira', 'Os mentores explicaram tudo sem complicar e me ajudaram a enxergar um caminho real para trabalhar na área.', '/placeholders/student-avatar.svg', 2, TRUE),
    ('20000000-0000-4000-8000-000000000003', 'Mariana Souza', 'Comunidade local', 'Participar do encontro abriu minha cabeça para design e produto — hoje já estou estudando para o próximo hackathon.', '/placeholders/student-avatar.svg', 3, TRUE);

-- 3. Guias rápidos de apoio (/apoio)
INSERT INTO support_resources (id, title, description, resource_url, display_order, is_published) VALUES
    ('30000000-0000-4000-8000-000000000001', 'Guia: O que é um Hackathon?', 'Explicação direta para quem vai participar pela primeira vez.', NULL, 1, TRUE),
    ('30000000-0000-4000-8000-000000000002', 'Primeiros passos no CHAMA', 'Como funcionam as inscrições, equipes e mentorias nos encontros.', NULL, 2, TRUE),
    ('30000000-0000-4000-8000-000000000003', 'Trilhas em tecnologia para iniciantes', 'Diferença entre programação, design, produto e dados em linguagem simples.', NULL, 3, TRUE);

-- 4. Perguntas Frequentes (/faq)
INSERT INTO faq_items (id, question, answer, category, display_order, is_published) VALUES
    ('40000000-0000-4000-8000-000000000001', 'Preciso saber programar para participar?', 'Não. Os ideathons, hackathons e encontros do CHAMA foram pensados justamente para quem está tendo o primeiro contato com tecnologia. Mentores acompanham cada equipe durante toda a atividade.', 'participacao', 1, TRUE),
    ('40000000-0000-4000-8000-000000000002', 'Participar dos eventos tem algum custo?', 'Não. Todas as atividades organizadas pelo CHAMA são 100% gratuitas para jovens de escolas públicas e comunidades.', 'participacao', 2, TRUE),
    ('40000000-0000-4000-8000-000000000003', 'Preciso levar meu próprio computador?', 'Quando o encontro exige computador, avisamos na descrição do evento e priorizamos locais com estrutura disponível para quem não tem equipamento.', 'logistica', 3, TRUE),
    ('40000000-0000-4000-8000-000000000004', 'Qual é a faixa etária para participar?', 'Jovens de escolas públicas e comunidades. Para menores de 18 anos, exigimos o registro de consentimento de um dos pais ou responsável legal conforme o Art. 14 da LGPD.', 'lgpd', 4, TRUE),
    ('40000000-0000-4000-8000-000000000005', 'Posso me inscrever sozinho(a) sem já ter uma equipe?', 'Sim. A maioria dos participantes chega individualmente e formamos as equipes de forma acolhedora no início do encontro.', 'participacao', 5, TRUE),
    ('40000000-0000-4000-8000-000000000006', 'Como minha escola pode receber um encontro do CHAMA?', 'Professores, direções e grêmios estudantis podem entrar em contato pela página de Contato selecionando o assunto "Levar o CHAMA para minha escola".', 'escolas', 6, TRUE);

-- 5. Documento legal vigente (/privacidade e /termos)
INSERT INTO legal_documents (id, version, title, intro, minors_heading, minors_body, content_json, is_current, published_at) VALUES
    (
        '50000000-0000-4000-8000-000000000001',
        '2026-11',
        'Termos de Compromisso e Política de Privacidade',
        'Explicamos em linguagem clara como o CHAMA trata os dados informados nas inscrições e quais são os compromissos de convivência nos encontros.',
        'Participação de menores de 18 anos (LGPD — Art. 14)',
        'O tratamento de dados pessoais de crianças e adolescentes é realizado sempre em seu melhor interesse. Para menores de 18 anos, é necessário consentimento específico de pelo menos um dos pais ou responsável legal.',
        '[{"id":"termos","heading":"1. Termos de Compromisso nos encontros","paragraphs":["O CHAMA é um projeto social gratuito voltado à educação em tecnologia para jovens de escolas públicas e comunidades. Ao se inscrever, cada participante concorda em manter um ambiente acolhedor, respeitoso e livre de qualquer forma de discriminação ou assédio."]},{"id":"dados-coletados","heading":"2. Quais dados coletamos e por quê","paragraphs":["Coletamos apenas o mínimo necessário para organizar os encontros e responder mensagens: nome completo, canal de contato, data de nascimento e cidade/bairro.","Os quizzes no site funcionam sem exigir cadastro nem enviar dados pessoais."]},{"id":"compartilhamento","heading":"3. Armazenamento e compartilhamento","paragraphs":["Os dados de inscrição são utilizados exclusivamente pela organização do CHAMA para confirmação de presença, logística do local e envio de informações relacionadas ao encontro escolhido.","Não vendemos nem compartilhamos dados pessoais com terceiros para fins comerciais."]},{"id":"direitos","heading":"4. Seus direitos segundo a LGPD","paragraphs":["A qualquer momento você (ou seu responsável legal) pode solicitar acesso, correção, anonimização ou exclusão definitiva dos seus dados registrados em nossa plataforma."]}]',
        TRUE,
        '2026-11-01T00:00:00Z'
    );

-- 6. Quizzes oficiais (/quizzes)
INSERT INTO quizzes (id, slug, mode, title, subtitle, xp_reward, is_published, display_order) VALUES
    ('60000000-0000-4000-8000-000000000001', 'knowledge-v1', 'KNOWLEDGE', 'Teste seus conhecimentos', 'Cinco perguntas rápidas para aquecer sobre tecnologia, web e como funciona um hackathon — sem nota nem pressão.', 25, TRUE, 1),
    ('60000000-0000-4000-8000-000000000002', 'career-v1', 'CAREER', 'Descubra o seu caminho', 'Responda cinco cenários práticos para descobrir qual trilha em tecnologia combina mais com o seu jeito de criar.', 15, TRUE, 2);

-- Trilhas do quiz de carreira (career-v1)
INSERT INTO quiz_tracks (id, quiz_id, code, title, summary, next_step) VALUES
    ('61000000-0000-4000-8000-000000000001', '60000000-0000-4000-8000-000000000002', 'dev', 'Desenvolvimento & Engenharia', 'Você gosta de entender como as coisas funcionam por dentro, resolver desafios lógicos e transformar ideias em código funcionando.', 'Comece explorando lógica de programação, HTML/CSS/JavaScript ou Python e construa um primeiro projeto simples no próximo hackathon.'),
    ('61000000-0000-4000-8000-000000000002', '60000000-0000-4000-8000-000000000002', 'design', 'Design & Experiência (UX/UI)', 'Você tem olhar atento para clareza, estética, acessibilidade e para como as pessoas vão sentir e usar uma ferramenta.', 'Experimente desenhar telas simples de um app que resolve um problema da sua escola e teste com colegas para ouvir o que funciona.'),
    ('61000000-0000-4000-8000-000000000003', '60000000-0000-4000-8000-000000000002', 'dados', 'Dados & Inteligência', 'Você curte investigar padrões, organizar informações soltas e usar fatos para responder perguntas difíceis com clareza.', 'Explore planilhas, gráficos e noções iniciais de SQL ou Python para transformar dados do dia a dia em decisões concretas.'),
    ('61000000-0000-4000-8000-000000000004', '60000000-0000-4000-8000-000000000002', 'produto', 'Produto, Comunicação & Liderança', 'Você conecta pessoas, enxerga o problema de quem usa, organiza prioridades e sabe explicar uma ideia de forma que todo mundo entende.', 'Nos ideathons do CHAMA, experimente liderar a pesquisa com usuários, organizar o tempo do time e apresentar o pitch final.');

-- Perguntas e opções do quiz de conhecimentos (knowledge-v1)
INSERT INTO quiz_questions (id, quiz_id, prompt, explanation, display_order) VALUES
    ('62000000-0000-4000-8000-000000000001', '60000000-0000-4000-8000-000000000001', 'O que acontece em um hackathon ou ideathon?', 'Hackathons e ideathons são maratonas colaborativas onde equipes pensam e prototipam soluções para problemas reais com apoio de mentores.', 1),
    ('62000000-0000-4000-8000-000000000002', '60000000-0000-4000-8000-000000000001', 'Qual papel o HTML cumpre em uma página da web?', 'O HTML define a estrutura e o significado do conteúdo (títulos, parágrafos, links, formulários); o CSS cuida do visual e o JavaScript da interatividade.', 2),
    ('62000000-0000-4000-8000-000000000003', '60000000-0000-4000-8000-000000000001', 'Para que serve o Git em um projeto de software?', 'Git é um sistema de controle de versão: registra o histórico de alterações e permite que várias pessoas trabalhem no mesmo projeto sem sobrescrever o código umas das outras.', 3),
    ('62000000-0000-4000-8000-000000000004', '60000000-0000-4000-8000-000000000001', 'Qual é o objetivo da acessibilidade digital (a11y) em um site?', 'Acessibilidade digital garante que pessoas com diferentes necessidades (leitores de tela, navegação por teclado, alto contraste) consigam usar o site sem barreiras.', 4),
    ('62000000-0000-4000-8000-000000000005', '60000000-0000-4000-8000-000000000001', 'Como o front-end (site no navegador) costuma conversar com o back-end (servidor)?', 'Front-end e back-end geralmente trocam dados estruturados em JSON por meio de requisições HTTP (APIs REST), independentemente da linguagem usada no servidor.', 5);

INSERT INTO quiz_options (id, question_id, label, is_correct, track_code, display_order) VALUES
    ('63000000-0000-4000-8000-000000000001', '62000000-0000-4000-8000-000000000001', 'Uma competição para invadir sistemas e quebrar senhas', FALSE, NULL, 1),
    ('63000000-0000-4000-8000-000000000002', '62000000-0000-4000-8000-000000000001', 'Um encontro em equipe para criar ideias e protótipos resolvendo um problema real', TRUE, NULL, 2),
    ('63000000-0000-4000-8000-000000000003', '62000000-0000-4000-8000-000000000001', 'Uma prova escrita individual eliminatória de programação', FALSE, NULL, 3),

    ('63000000-0000-4000-8000-000000000004', '62000000-0000-4000-8000-000000000002', 'Define a estrutura e o conteúdo da página (textos, botões, links)', TRUE, NULL, 1),
    ('63000000-0000-4000-8000-000000000005', '62000000-0000-4000-8000-000000000002', 'Armazena senhas em um banco de dados na nuvem', FALSE, NULL, 2),
    ('63000000-0000-4000-8000-000000000006', '62000000-0000-4000-8000-000000000002', 'Aumenta a velocidade da conexão Wi-Fi do celular', FALSE, NULL, 3),

    ('63000000-0000-4000-8000-000000000007', '62000000-0000-4000-8000-000000000003', 'Controlar o histórico de versões e colaborar em código em equipe', TRUE, NULL, 1),
    ('63000000-0000-4000-8000-000000000008', '62000000-0000-4000-8000-000000000003', 'Criar ilustrações vetoriais e animações 3D', FALSE, NULL, 2),
    ('63000000-0000-4000-8000-000000000009', '62000000-0000-4000-8000-000000000003', 'Substituir o navegador de internet', FALSE, NULL, 3),

    ('63000000-0000-4000-8000-000000000010', '62000000-0000-4000-8000-000000000004', 'Colocar o máximo de animações pesadas na tela inicial', FALSE, NULL, 1),
    ('63000000-0000-4000-8000-000000000011', '62000000-0000-4000-8000-000000000004', 'Garantir que qualquer pessoa consiga ler, navegar e usar o site sem barreiras', TRUE, NULL, 2),
    ('63000000-0000-4000-8000-000000000012', '62000000-0000-4000-8000-000000000004', 'Fazer o site funcionar apenas em computadores de última geração', FALSE, NULL, 3),

    ('63000000-0000-4000-8000-000000000013', '62000000-0000-4000-8000-000000000005', 'Por meio de requisições HTTP trocando dados em formato JSON (API)', TRUE, NULL, 1),
    ('63000000-0000-4000-8000-000000000014', '62000000-0000-4000-8000-000000000005', 'Copiando arquivos manualmente por pen drive', FALSE, NULL, 2),
    ('63000000-0000-4000-8000-000000000015', '62000000-0000-4000-8000-000000000005', 'Eles precisam obrigatoriamente ser escritos na mesma linguagem', FALSE, NULL, 3);

-- Perguntas e opções do quiz de carreira (career-v1)
INSERT INTO quiz_questions (id, quiz_id, prompt, explanation, display_order) VALUES
    ('62000000-0000-4000-8000-000000000006', '60000000-0000-4000-8000-000000000002', 'Sua escola precisa criar um aplicativo para organizar horários e avisos. Qual parte você escolhe liderar?', NULL, 1),
    ('62000000-0000-4000-8000-000000000007', '60000000-0000-4000-8000-000000000002', 'Quando você usa um site ou aplicativo novo, o que chama sua atenção primeiro?', NULL, 2),
    ('62000000-0000-4000-8000-000000000008', '60000000-0000-4000-8000-000000000002', 'Em um trabalho em grupo com prazo apertado, qual costuma ser o seu ponto forte?', NULL, 3),
    ('62000000-0000-4000-8000-000000000009', '60000000-0000-4000-8000-000000000002', 'Qual destes desafios parece mais interessante para você passar uma tarde resolvendo?', NULL, 4),
    ('62000000-0000-4000-8000-000000000010', '60000000-0000-4000-8000-000000000002', 'Ao final de um hackathon, o que te deixaria mais satisfeito(a)?', NULL, 5);

INSERT INTO quiz_options (id, question_id, label, is_correct, track_code, display_order) VALUES
    ('63000000-0000-4000-8000-000000000016', '62000000-0000-4000-8000-000000000006', 'Programar as telas e fazer os botões funcionarem de verdade', FALSE, 'dev', 1),
    ('63000000-0000-4000-8000-000000000017', '62000000-0000-4000-8000-000000000006', 'Desenhar o visual, cores e o fluxo para ficar simples de usar', FALSE, 'design', 2),
    ('63000000-0000-4000-8000-000000000018', '62000000-0000-4000-8000-000000000006', 'Levantar quais avisos os alunos mais perdem usando pesquisas e números', FALSE, 'dados', 3),
    ('63000000-0000-4000-8000-000000000019', '62000000-0000-4000-8000-000000000006', 'Definir o que entra primeiro na versão inicial e coordenar o time', FALSE, 'produto', 4),

    ('63000000-0000-4000-8000-000000000020', '62000000-0000-4000-8000-000000000007', 'Como ele foi construído e por que carrega tão rápido', FALSE, 'dev', 1),
    ('63000000-0000-4000-8000-000000000021', '62000000-0000-4000-8000-000000000007', 'Se a leitura está limpa, bonita e intuitiva sem confundir', FALSE, 'design', 2),
    ('63000000-0000-4000-8000-000000000022', '62000000-0000-4000-8000-000000000007', 'Como ele recomenda coisas certeiras com base no que eu cliquei', FALSE, 'dados', 3),
    ('63000000-0000-4000-8000-000000000023', '62000000-0000-4000-8000-000000000007', 'Se ele realmente resolve um problema útil para quem precisa', FALSE, 'produto', 4),

    ('63000000-0000-4000-8000-000000000024', '62000000-0000-4000-8000-000000000008', 'Resolver travas técnicas e construir a entrega passo a passo', FALSE, 'dev', 1),
    ('63000000-0000-4000-8000-000000000025', '62000000-0000-4000-8000-000000000008', 'Deixar a apresentação clara, visual e agradável de acompanhar', FALSE, 'design', 2),
    ('63000000-0000-4000-8000-000000000026', '62000000-0000-4000-8000-000000000008', 'Checar fatos, organizar tabelas e garantir que nada está errado', FALSE, 'dados', 3),
    ('63000000-0000-4000-8000-000000000027', '62000000-0000-4000-8000-000000000008', 'Alinhar o grupo, dividir tarefas e apresentar a ideia para a turma', FALSE, 'produto', 4),

    ('63000000-0000-4000-8000-000000000028', '62000000-0000-4000-8000-000000000009', 'Descobrir por que um código deu erro e fazer o sistema rodar liso', FALSE, 'dev', 1),
    ('63000000-0000-4000-8000-000000000029', '62000000-0000-4000-8000-000000000009', 'Redesenhar uma página confusa até qualquer pessoa entender em segundos', FALSE, 'design', 2),
    ('63000000-0000-4000-8000-000000000030', '62000000-0000-4000-8000-000000000009', 'Analisar uma lista grande de respostas e encontrar um padrão escondido', FALSE, 'dados', 3),
    ('63000000-0000-4000-8000-000000000031', '62000000-0000-4000-8000-000000000009', 'Conversar com estudantes para descobrir qual projeto teria mais impacto', FALSE, 'produto', 4),

    ('63000000-0000-4000-8000-000000000032', '62000000-0000-4000-8000-000000000010', 'Ver o protótipo rodando ao vivo no celular sem quebrar', FALSE, 'dev', 1),
    ('63000000-0000-4000-8000-000000000033', '62000000-0000-4000-8000-000000000010', 'Ouvir alguém dizer que a interface ficou clara e fácil de usar', FALSE, 'design', 2),
    ('63000000-0000-4000-8000-000000000034', '62000000-0000-4000-8000-000000000010', 'Mostrar um gráfico que prova por que a solução faz diferença', FALSE, 'dados', 3),
    ('63000000-0000-4000-8000-000000000035', '62000000-0000-4000-8000-000000000010', 'Apresentar a história do projeto e convencer a banca da ideia', FALSE, 'produto', 4);
