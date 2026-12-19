package apiclientes.api;

import java.io.IOException;
import java.net.InetSocketAddress; //classe responsável por representar um endereço de rede, composto por um endereço IP e uma porta.
import java.util.concurrent.ExecutorService; //permite gerenciar e controlar a execução de tarefas em diferentes threads.
import java.util.concurrent.Executors; //fornece métodos para criar executores de tarefas.

import com.sun.net.httpserver.HttpServer; //responsável por criar e executar um servidor HTTP

import apiclientes.facade.ClienteFacade; //classe intermediária entre as requisições (handlers) e as funcionalidades 
										 // centraliza o acesso às operações (criarCliente, ...) 

/** Ponto de entrada do servidor HTTP local. O primeiro argumento pode substituir a porta 8080.
 * Inicia o servidor, configura como as requisições serão atendidas e registra o 
 * handler (componente que recebe e processa/trata a requisição da API) responsável por recebê-las.
 */
public class ApiClientes {
	public static void main(String[] args) throws IOException {
		int porta = args.length == 0 ? 8080 : Integer.parseInt(args[0]); //: converte o primeiro argumento recebido para um número inteiro.
		MenuClientesHttpHandler menu = new MenuClientesHttpHandler(new ClientesHttpHandler(new ClienteFacade()));
		HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", porta), 0);
		ExecutorService executor = Executors.newFixedThreadPool(4);
		servidor.setExecutor(executor);
		servidor.createContext("/", menu);
		// Ao encerrar o processo, fecha a porta e finaliza as threads de atendimento.
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			servidor.stop(1);
			executor.shutdownNow();
		}));
		servidor.start();

		System.out.printf("Menu de clientes em http://127.0.0.1:%d/%n", servidor.getAddress().getPort());
		System.out.printf("API de clientes em http://127.0.0.1:%d/clientes%n", servidor.getAddress().getPort());
	}
}
