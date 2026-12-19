package apiclientes.cep;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Cliente do ViaCEP. A aplicação usa uma instância padrão compartilhada e reutiliza
 * o {@link HttpClient} para as consultas. O Jackson lê o JSON recebido e o método
 * de consulta mapeia os campos de endereço do provedor para um {@link Endereco}.
 */
public class CepApi {

	private static final Pattern FORMATO_CEP = Pattern.compile("[0-9]{5}-?[0-9]{3}");
	private static final CepApi INSTANCIA = new CepApi(URI.create("https://viacep.com.br/ws/"));
	private final URI urlBase;
	private final HttpClient clienteHttp = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(5))
			.build();
	private final ObjectMapper json = new ObjectMapper();

	CepApi(URI urlBase) {
		this.urlBase = urlBase;
	}

	public static CepApi getInstancia() {
		return INSTANCIA;
	}

	public Endereco consultar(String cep) {
		return consultar(cep, null);
	}

	/**
	 * Valida o CEP e reutiliza o endereço cadastrado quando os oito dígitos coincidem.
	 * Se os dígitos forem diferentes ou o endereço estiver ausente, consulta o ViaCEP.
	 */
	public Endereco consultar(String cep, Endereco enderecoCadastrado) {
		String cepNormalizado = normalizarCep(cep).orElseThrow(() ->
				new IllegalArgumentException("Informe um CEP com 8 dígitos, como 01001-000."));
		if (enderecoCadastrado != null
				&& normalizarCep(enderecoCadastrado.cep()).filter(cepNormalizado::equals).isPresent()) {
			return enderecoCadastrado;
		}

		HttpRequest requisicao = HttpRequest.newBuilder(urlBase.resolve(cepNormalizado + "/json/"))
				.timeout(Duration.ofSeconds(10))
				.GET()
				.build();

		HttpResponse<String> resposta;
		try {
			resposta = clienteHttp.send(requisicao, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new ViaCepException("Falha de comunicação com o ViaCEP.", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ViaCepException("Consulta ao ViaCEP interrompida.", e);
		}

		if (resposta.statusCode() != 200) {
			throw new ViaCepException("ViaCEP retornou HTTP " + resposta.statusCode() + ".");
		}

		JsonNode dados;
		try {
			dados = json.readTree(resposta.body());
		} catch (JsonProcessingException e) {
			throw new ViaCepException("ViaCEP retornou um JSON inválido.", e);
		}
		if (dados == null || !dados.isObject()) {
			throw new ViaCepException("ViaCEP retornou um JSON inválido.");
		}
		// O ViaCEP também informa CEP inexistente no corpo de uma resposta HTTP 200.
		if (dados.path("erro").asBoolean()) {
			throw new NoSuchElementException("CEP não encontrado: " + cepNormalizado);
		}

		String cepRetornado = dados.path("cep").asText("");
		String localidade = dados.path("localidade").asText("");
		String uf = dados.path("uf").asText("");
		if (cepRetornado.isBlank() || localidade.isBlank() || uf.isBlank()) {
			throw new ViaCepException("ViaCEP retornou um endereço incompleto.");
		}

		return new Endereco(
				cepRetornado,
				dados.path("logradouro").asText(""),
				dados.path("complemento").asText(""),
				dados.path("unidade").asText(""),
				dados.path("bairro").asText(""),
				localidade,
				uf,
				dados.path("estado").asText(""),
				dados.path("regiao").asText(""),
				dados.path("ibge").asText(""),
				dados.path("gia").asText(""),
				dados.path("ddd").asText(""),
				dados.path("siafi").asText(""));
	}

	private static Optional<String> normalizarCep(String cep) {
		String entrada = cep == null ? "" : cep.strip();
		if (!FORMATO_CEP.matcher(entrada).matches()) {
			return Optional.empty();
		}
		return Optional.of(entrada.replace("-", ""));
	}
}
