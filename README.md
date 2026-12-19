# API de clientes com ViaCEP

A aplicação oferece um menu web e uma API REST para cadastrar, listar, buscar, editar e excluir clientes. O usuário informa nome, CPF e CEP. A aplicação valida o CPF, impede CPFs (mok) repetidos, consulta o ViaCEP e guarda o cadastro com o endereço completo em memória.

## Como executar

Use JDK 16 ou superior, Maven e acesso ao ViaCEP para as consultas de endereço. No PowerShell, a partir da pasta do projeto, execute estes comandos.

```powershell
mvn compile dependency:copy-dependencies
java -cp 'target/classes;target/dependency/*' apiclientes.api.ApiClientes
```

Abra [o menu web](http://127.0.0.1:8080/) no navegador. A opção **Consultar CEP** mostra o endereço retornado pelo ViaCEP. **Ver JSON da API** abre a lista em JSON em [/clientes](http://127.0.0.1:8080/clientes).

O endereço `127.0.0.1` atende requisições na própria máquina. Para escolher outra porta, passe o número após `ApiClientes`. O servidor usa um executor com quatro threads para atender requisições concorrentes. Os dados ficam em memória durante a execução do servidor.

Em uma IDE, importe a pasta como projeto Maven para carregar a dependência do Jackson. `compile` gera as classes em `target/classes`. `dependency:copy-dependencies` coloca os JARs em `target/dependency`. A opção `-cp` informa ao Java onde encontrar as classes da aplicação e suas dependências.

## Onde está cada parte

O Maven compila o pacote `apiclientes` a partir de `src/main/java`. Os arquivos do navegador em `src/main/resources/web` são copiados para o classpath junto com as classes Java.

```text
src/main/
├── java/apiclientes/
│   ├── api/       # Servidor, menu e rotas REST
│   ├── cep/       # Consulta ao ViaCEP e dados de endereço
│   ├── crm/       # Modelo e armazenamento de clientes
│   └── facade/    # Coordenação das operações
└── resources/web/ # HTML, CSS e JavaScript
```

| Arquivo | Responsabilidade |
| --- | --- |
| [ApiClientes.java](src/main/java/apiclientes/api/ApiClientes.java) | Inicia o servidor local, configura o executor de requisições e registra o handler. |
| [MenuClientesHttpHandler.java](src/main/java/apiclientes/api/MenuClientesHttpHandler.java) | Serve os arquivos do menu na mesma origem da API REST. |
| [ClientesHttpHandler.java](src/main/java/apiclientes/api/ClientesHttpHandler.java) | Identifica a rota e o método HTTP, lê o JSON recebido e escreve a resposta com o status adequado. |
| [ClienteFacade.java](src/main/java/apiclientes/facade/ClienteFacade.java) | Coordena as operações de clientes entre a API, o CRM e a consulta de CEP. |
| [CrmService.java](src/main/java/apiclientes/crm/CrmService.java) e [Cliente.java](src/main/java/apiclientes/crm/Cliente.java) | Guardam e representam clientes. O CRM gera o ID, mantém o CPF como índice único e usa o ID como chave do cadastro. |
| [CepApi.java](src/main/java/apiclientes/cep/CepApi.java), [Endereco.java](src/main/java/apiclientes/cep/Endereco.java) e [ViaCepException.java](src/main/java/apiclientes/cep/ViaCepException.java) | Validam e consultam o CEP, representam o endereço e identificam falhas da integração. |
| [index.html](src/main/resources/web/index.html), [menu.css](src/main/resources/web/menu.css) e [menu.js](src/main/resources/web/menu.js) | Compõem o menu do navegador. O JavaScript usa as rotas REST para acessar os mesmos cadastros de `/clientes`. |
| [pom.xml](pom.xml) | Declara a dependência do Jackson, a versão do compilador e a codificação. |

## ClienteFacade e subsistemas

A `ClienteFacade` aplica o padrão Facade às operações de clientes. Em `criarCliente(nome, cpf, cep)`, ela valida o nome e o CPF, pede o endereço a `CepApi` e entrega o resultado a `CrmService`. Na leitura e na exclusão, ela usa diretamente o CRM.

## Bibliotecas e ferramentas

| Componente | Onde entra no projeto |
| --- | --- |
| `HttpServer` do JDK, módulo `jdk.httpserver` | Recebe as requisições feitas à nossa API local. `HttpExchange` fornece método, caminho, cabeçalhos e corpo de cada requisição. [Documentação do servidor HTTP](https://docs.oracle.com/en/java/javase/16/docs/api/jdk.httpserver/com/sun/net/httpserver/HttpServer.html) |
| `HttpClient` do JDK, módulo `java.net.http` | Envia o `GET` HTTPS ao ViaCEP e recebe a resposta. O cliente configura 5 segundos para conectar, e a requisição configura um timeout de 10 segundos. [Documentação do cliente HTTP](https://docs.oracle.com/en/java/javase/16/docs/api/java.net.http/java/net/http/HttpClient.html) |
| Jackson Databind `2.21.4` | `ObjectMapper.readTree(...)` lê o JSON em uma estrutura `JsonNode`. A integração extrai o endereço recebido do ViaCEP. O handler lê `nome`, `cpf` e `cep` na entrada e usa `writeValueAsBytes(...)` para gerar as respostas JSON. [Documentação do Jackson Databind](https://github.com/FasterXML/jackson-databind) |
| Maven | Lê o `pom.xml`, resolve o Jackson e suas dependências e compila os arquivos de `src/main/java`. O projeto usa o Maven Compiler Plugin `3.14.1` com `release` 16 e codificação UTF-8. [Ciclo de vida do Maven](https://maven.apache.org/guides/introduction/introduction-to-the-lifecycle.html) |
| ViaCEP | Serviço externo que devolve os dados de endereço para um CEP de oito dígitos. A aplicação consulta a rota `/ws/{cep}/json/`. [Documentação do ViaCEP](https://viacep.com.br/) |

`jackson-databind` é a dependência declarada pelo projeto. O Maven também resolve `jackson-core`, que fornece a leitura e a escrita de JSON em baixo nível, e `jackson-annotations`, que fornece as anotações de mapeamento do Jackson. São dependências transitivas, ou seja, chegam por meio de outra dependência. [Componentes do Jackson](https://github.com/FasterXML/jackson-databind)

- `ConcurrentHashMap` = armazenamento temporário dos clientes em memória;

`Cliente` e `Endereco` são `record`s, usados aqui para representar dados imutáveis. Por exemplo, `cliente.id()` lê o ID e `cliente.endereco().cidade()` lê a cidade do cadastro. O `Optional<Cliente>` representa um resultado que pode estar vazio, como uma busca por ID ausente.

O CRM usa `ConcurrentHashMap<Long, Cliente>` para acessar os cadastros pelo ID, um mapa concorrente de CPF para impedir duplicidades e `AtomicLong` para gerar IDs distintos quando chegam requisições simultâneas. A validação aceita CPF com dígitos ou pontuação comum, remove a pontuação e verifica os dígitos verificadores. A listagem cria uma lista ordenada por ID. Na atualização, o CRM substitui o registro apenas se ele ainda existir no mapa e o novo CPF não estiver associado a outro cliente.

## Como uma requisição percorre o projeto

### Cadastro

```mermaid
sequenceDiagram
    actor Usuario as Cliente HTTP
    participant Handler as ClientesHttpHandler
    participant ClienteFacade
    participant CEP as CepApi
    participant ViaCEP
    participant CRM as CrmService
    Usuario->>Handler: POST /clientes com nome, cpf e cep
    Handler->>ClienteFacade: criarCliente(nome, cpf, cep)
    ClienteFacade->>CEP: consultar(cep)
    CEP->>ViaCEP: GET /ws/{cep}/json/
    ViaCEP-->>CEP: JSON com endereço
    CEP-->>ClienteFacade: Endereco
    ClienteFacade->>CRM: gravarCliente(nome, cpf, endereco)
    CRM-->>ClienteFacade: Cliente com ID
    ClienteFacade-->>Handler: Cliente
    Handler-->>Usuario: 201 com Location e JSON
```

1. O handler verifica se o pedido usa `application/json` e se os campos `nome`, `cpf` e `cep` são textos.
2. A `ClienteFacade` rejeita nomes em branco e retira espaços nas extremidades. Ela normaliza o CPF para 11 dígitos e valida o formato e os dígitos verificadores. O subsistema de CEP aceita oito dígitos com ou sem o hífen na posição esperada. Por exemplo, `01001-000` vira `01001000` para a chamada externa. Manter o CEP como texto preserva o zero inicial.
3. O ViaCEP devolve os dados do endereço. O Jackson lê o JSON e `CepApi` monta `Endereco` com CEP, logradouro, complemento, unidade, bairro, localidade, UF, estado, região, IBGE, GIA, DDD e SIAFI. O campo `cidade` é mantido como alias de `localidade` na resposta da API. Um CEP inexistente pode chegar em uma resposta HTTP `200` com o campo `erro` sinalizado. [Contrato de consulta do ViaCEP](https://viacep.com.br/)
4. Com um endereço válido, a `ClienteFacade` passa o nome e o endereço ao CRM. O CRM gera um ID, grava o cliente e devolve o registro. O handler retorna `201` com o JSON do cliente e o cabeçalho `Location` apontando para `/clientes/{id}`.

### Leitura, atualização e exclusão

- **Listar e buscar.** A `ClienteFacade` lê os dados do CRM. A listagem vazia vira `[]`, e um ID ausente vira `404` na API.
- **Atualizar.** O `PUT` recebe novamente `nome`, `cpf` e `cep`. A `ClienteFacade` localiza o cliente e mantém seu ID. Quando os dígitos do CEP são os mesmos, ela reaproveita o endereço. Quando mudam, ela resolve o novo endereço antes de substituir o registro. Uma falha de validação ou consulta preserva os dados anteriores.
- **Excluir.** O CRM remove o registro pelo ID. A API responde `204` sem corpo quando remove um cliente e `404` se o ID estiver ausente.

## Rotas e respostas

| Método | Rota | Sucesso |
| --- | --- | --- |
| `POST` | `/clientes` | `201` com o cliente criado e o cabeçalho `Location` |
| `GET` | `/clientes` | `200` com a lista de clientes |
| `GET` | `/clientes/{id}` | `200` com o cliente |
| `PUT` | `/clientes/{id}` | `200` com o cliente atualizado |
| `DELETE` | `/clientes/{id}` | `204` sem corpo |
| `GET` | `/ceps/{cep}` | `200` com o endereço consultado |

`POST` e `PUT` recebem `nome`, `cpf` e `cep` como texto, com `Content-Type: application/json`. O CEP continua sendo consultado no cadastro e quando muda na atualização.

Um cadastro com nome `Ana`, CPF `52998224725` e CEP `01001000` em um CRM vazio produz um JSON com esta estrutura.

```json
{
  "id": 1,
  "nome": "Ana",
  "cpf": "52998224725",
  "endereco": {
    "cep": "01001-000",
    "logradouro": "Praça da Sé",
    "complemento": "lado ímpar",
    "unidade": "",
    "bairro": "Sé",
    "localidade": "São Paulo",
    "uf": "SP",
    "estado": "São Paulo",
    "regiao": "Sudeste",
    "ibge": "3550308",
    "gia": "1004",
    "ddd": "11",
    "siafi": "7107",
    "cidade": "São Paulo"
  }
}
```

```powershell
$base = 'http://127.0.0.1:8080/clientes'
$cliente = Invoke-RestMethod -Method Post -Uri $base -ContentType 'application/json' -Body '{"nome":"Venilton","cpf":"52998224725","cep":"14801788"}'
Invoke-RestMethod -Uri $base
Invoke-RestMethod -Uri "$base/$($cliente.id)"
Invoke-RestMethod -Method Put -Uri "$base/$($cliente.id)" -ContentType 'application/json' -Body '{"nome":"Venilton","cpf":"52998224725","cep":"01001-000"}'
Invoke-RestMethod -Method Delete -Uri "$base/$($cliente.id)"
```

As respostas de erro usam JSON com o campo `erro`, como `{"erro":"Cliente não encontrado."}`.

| Status | Quando acontece |
| --- | --- |
| `400` | ID inválido, JSON malformado, campos fora do tipo esperado, nome em branco, CPF inválido ou CEP malformado. |
| `409` | CPF já associado a outro cliente. |
| `404` | Rota inexistente ou cliente ausente. |
| `405` | Método indisponível na rota. O cabeçalho `Allow` informa os métodos aceitos. |
| `415` | `POST` ou `PUT` com tipo de conteúdo diferente de `application/json` ou sem esse cabeçalho. |
| `422` | CEP de formato válido marcado como inexistente pelo ViaCEP. |
| `500` | Falha interna inesperada durante o processamento da requisição. |
| `502` | Falha de comunicação com o ViaCEP, resposta HTTP inesperada ou dados inválidos retornados pelo serviço. |
