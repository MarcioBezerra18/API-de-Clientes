package apiclientes.api;

import java.io.IOException;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import apiclientes.cep.ViaCepException;
import apiclientes.crm.Cliente;
import apiclientes.crm.CpfDuplicadoException;
import apiclientes.facade.ClienteFacade;

/**
 * Liga as rotas HTTP aos métodos da {@link ClienteFacade}. Lê o JSON de entrada,
 * converte os resultados em JSON e escolhe o status HTTP de cada resposta.
 */
final class ClientesHttpHandler implements HttpHandler {
	private static final String ROTA_CLIENTES = "/clientes";
	private static final Pattern ROTA_CLIENTE = Pattern.compile(ROTA_CLIENTES + "/([^/]+)");
	private static final Pattern ROTA_CEP = Pattern.compile("/ceps/([^/]+)");
	private static final System.Logger LOGGER = System.getLogger(ClientesHttpHandler.class.getName());
	// Espera um único valor JSON e rejeita conteúdo extra após o objeto recebido.
	private final ObjectMapper json = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
	private final ClienteFacade clienteFacade;

	ClientesHttpHandler(ClienteFacade clienteFacade) {
		this.clienteFacade = clienteFacade;
	}

	@Override
	public void handle(HttpExchange troca) throws IOException {
		try (troca) {
			Resposta resposta = tratar(troca);
			if (resposta.corpo() == null || "HEAD".equals(troca.getRequestMethod())) {
				troca.sendResponseHeaders(resposta.status(), -1);
				return;
			}

			byte[] corpo = json.writeValueAsBytes(resposta.corpo());
			troca.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
			troca.sendResponseHeaders(resposta.status(), corpo.length);
			troca.getResponseBody().write(corpo);
		}
	}

	/** Traduz falhas de entrada e da integração com o ViaCEP para o contrato HTTP. */
	private Resposta tratar(HttpExchange troca) throws IOException {
		try {
			return rotear(troca);
		} catch (JsonProcessingException e) {
			return erro(400, "Envie um JSON válido.");
		} catch (IllegalArgumentException e) {
			return erro(400, e.getMessage());
		} catch (CpfDuplicadoException e) {
			return erro(409, e.getMessage());
		} catch (NoSuchElementException e) {
			return erro(422, e.getMessage());
		} catch (ViaCepException e) {
			return erro(502, e.getMessage());
		} catch (RuntimeException e) {
			LOGGER.log(System.Logger.Level.ERROR, "Falha ao processar a requisição.", e);
			return erro(500, "Erro interno ao processar a requisição.");
		}
	}

	/** Roteia o pedido pelo par caminho e método HTTP. */
	private Resposta rotear(HttpExchange troca) throws IOException {
		String caminho = troca.getRequestURI().getPath();
		String metodo = troca.getRequestMethod();
		if (ROTA_CLIENTES.equals(caminho) || (ROTA_CLIENTES + "/").equals(caminho)) {
			return switch (metodo) {
				case "GET" -> new Resposta(200, clienteFacade.listarClientes());
				case "POST" -> gravar(troca, null);
				default -> metodoNaoPermitido(troca, "GET, POST");
			};
		}

		Matcher cep = ROTA_CEP.matcher(caminho);
		if (cep.matches()) {
			return "GET".equals(metodo)
					? new Resposta(200, clienteFacade.consultarEndereco(cep.group(1)))
					: metodoNaoPermitido(troca, "GET");
		}

		Matcher cliente = ROTA_CLIENTE.matcher(caminho);
		if (!cliente.matches()) {
			return erro(404, "Rota não encontrada.");
		}

		long id = lerId(cliente.group(1));
		return switch (metodo) {
			case "GET" -> responderCliente(clienteFacade.buscarCliente(id));
			case "PUT" -> gravar(troca, id);
			case "DELETE" -> clienteFacade.excluirCliente(id) ? new Resposta(204, null) : clienteNaoEncontrado();
			default -> metodoNaoPermitido(troca, "GET, PUT, DELETE");
		};
	}

	/** Valida o corpo comum ao POST e ao PUT. O POST chega sem ID e o PUT recebe o ID da rota. */
	private Resposta gravar(HttpExchange troca, Long id) throws IOException {
		String tipo = troca.getRequestHeaders().getFirst("Content-Type");
		if (tipo == null || !"application/json".equalsIgnoreCase(tipo.split(";", 2)[0].strip())) {
			return erro(415, "Use Content-Type: application/json.");
		}

		JsonNode corpo = json.readTree(troca.getRequestBody());
		if (corpo == null || !corpo.path("nome").isTextual()
				|| !corpo.path("cpf").isTextual() || !corpo.path("cep").isTextual()) {
			return erro(400, "Informe nome, cpf e cep como campos de texto.");
		}

		String nome = corpo.path("nome").textValue();
		String cpf = corpo.path("cpf").textValue();
		String cep = corpo.path("cep").textValue();
		if (id != null) {
			return responderCliente(clienteFacade.atualizarCliente(id, nome, cpf, cep));
		}

		Cliente cliente = clienteFacade.criarCliente(nome, cpf, cep);
		troca.getResponseHeaders().set("Location", ROTA_CLIENTES + "/" + cliente.id());
		return new Resposta(201, cliente);
	}

	private static long lerId(String segmento) {
		try {
			long id = Long.parseLong(segmento);
			if (id > 0) {
				return id;
			}
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Informe um ID inteiro positivo.", e);
		}
		throw new IllegalArgumentException("Informe um ID inteiro positivo.");
	}

	private static Resposta responderCliente(Optional<Cliente> cliente) {
		return cliente.map(valor -> new Resposta(200, valor))
				.orElseGet(ClientesHttpHandler::clienteNaoEncontrado);
	}

	private static Resposta clienteNaoEncontrado() {
		return erro(404, "Cliente não encontrado.");
	}

	private static Resposta metodoNaoPermitido(HttpExchange troca, String permitidos) {
		troca.getResponseHeaders().set("Allow", permitidos);
		return erro(405, "Método HTTP não permitido nesta rota.");
	}

	private static Resposta erro(int status, String mensagem) {
		return new Resposta(status, Map.of("erro", mensagem));
	}

	private record Resposta(int status, Object corpo) {
	}
}
