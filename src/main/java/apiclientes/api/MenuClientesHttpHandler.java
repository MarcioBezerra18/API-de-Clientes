package apiclientes.api;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

/** Serve os arquivos do menu no mesmo servidor que recebe as chamadas da API. */
final class MenuClientesHttpHandler implements HttpHandler {
	private final HttpHandler api;
	private final Map<String, Recurso> recursos;

	MenuClientesHttpHandler(HttpHandler api) throws IOException {
		this.api = api;
		this.recursos = Map.of(
				"/", carregar("index.html", "text/html; charset=UTF-8"),
				"/menu.css", carregar("menu.css", "text/css; charset=UTF-8"),
				"/menu.js", carregar("menu.js", "text/javascript; charset=UTF-8"));
	}

	@Override
	public void handle(HttpExchange troca) throws IOException {
		Recurso recurso = recursos.get(troca.getRequestURI().getPath());
		if (recurso == null) {
			api.handle(troca);
			return;
		}

		try (troca) {
			String metodo = troca.getRequestMethod();
			if (!"GET".equals(metodo) && !"HEAD".equals(metodo)) {
				troca.getResponseHeaders().set("Allow", "GET, HEAD");
				troca.sendResponseHeaders(405, -1);
				return;
			}

			troca.getResponseHeaders().set("Content-Type", recurso.tipo());
			troca.getResponseHeaders().set("Cache-Control", "no-cache");
			if ("HEAD".equals(metodo)) {
				troca.getResponseHeaders().set("Content-Length", Integer.toString(recurso.bytes().length));
				troca.sendResponseHeaders(200, -1);
				return;
			}
			troca.sendResponseHeaders(200, recurso.bytes().length);
			troca.getResponseBody().write(recurso.bytes());
		}
	}

	private static Recurso carregar(String nome, String tipo) throws IOException {
		try (InputStream arquivo = MenuClientesHttpHandler.class.getResourceAsStream("/web/" + nome)) {
			if (arquivo == null) {
				throw new IOException("Recurso do menu não encontrado: " + nome);
			}
			return new Recurso(tipo, arquivo.readAllBytes());
		}
	}

	private record Recurso(String tipo, byte[] bytes) {
	}
}
