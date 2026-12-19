package apiclientes.facade;

import java.util.List;
import java.util.Optional;

import apiclientes.cep.CepApi;
import apiclientes.cep.Endereco;
import apiclientes.crm.Cliente;
import apiclientes.crm.CrmService;

/**
 * Coordena o CRUD e a consulta de CEP solicitados pela API HTTP.
 * Coordena a validação do nome, a resolução do endereço e a gravação no CRM.
 * As operações de leitura e exclusão vão diretamente ao CRM.
 */
public class ClienteFacade {

	/** Obtém o endereço completo antes de gerar um ID e gravar o cliente. */
	public Cliente criarCliente(String nome, String cpf, String cep) {
		String nomeValidado = validarNome(nome);
		String cpfValidado = validarCpf(cpf);
		Endereco endereco = consultarEndereco(cep);
		return CrmService.gravarCliente(nomeValidado, cpfValidado, endereco);
	}

	/** Consulta o endereço de um CEP sem criar um cadastro no CRM. */
	public Endereco consultarEndereco(String cep) {
		return CepApi.getInstancia().consultar(cep);
	}

	public Optional<Cliente> buscarCliente(long id) {
		return CrmService.buscarCliente(id);
	}

	public List<Cliente> listarClientes() {
		return CrmService.listarClientes();
	}

	/**
	 * Busca o cliente antes de resolver o endereço e reaproveita o ID na gravação.
	 * A validação e a resolução do endereço precisam terminar antes da substituição no CRM.
	 */
	public Optional<Cliente> atualizarCliente(long id, String nome, String cpf, String cep) {
		return CrmService.buscarCliente(id).flatMap(cliente -> {
			String nomeValidado = validarNome(nome);
			String cpfValidado = validarCpf(cpf);
			Endereco endereco = CepApi.getInstancia().consultar(cep, cliente.endereco());
			return CrmService.atualizarCliente(id, nomeValidado, cpfValidado, endereco);
		});
	}

	public boolean excluirCliente(long id) {
		return CrmService.excluirCliente(id);
	}

	private static String validarNome(String nome) {
		if (nome == null || nome.isBlank()) {
			throw new IllegalArgumentException("Informe o nome do cliente.");
		}
		return nome.strip();
	}

	private static String validarCpf(String cpf) {
		if (cpf == null) {
			throw new IllegalArgumentException("Informe o CPF do cliente.");
		}
		String numeros = cpf.replaceAll("\\D", "");
		if (numeros.length() != 11 || numeros.matches("(\\d)\\1{10}")) {
			throw new IllegalArgumentException("Informe um CPF válido.");
		}

		if (!digitoValido(numeros, 9, 10) || !digitoValido(numeros, 10, 11)) {
			throw new IllegalArgumentException("Informe um CPF válido.");
		}
		return numeros;
	}

	private static boolean digitoValido(String cpf, int quantidade, int divisorPosicao) {
		int soma = 0;
		for (int i = 0; i < quantidade; i++) {
			soma += (cpf.charAt(i) - '0') * (divisorPosicao - i);
		}
		int resto = (soma * 10) % 11;
		int digito = resto == 10 ? 0 : resto;
		return digito == cpf.charAt(quantidade) - '0';
	}
}
