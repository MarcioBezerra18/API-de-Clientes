package apiclientes.crm;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import apiclientes.cep.Endereco;

/**
 * Armazena os clientes em memória durante a execução da aplicação.
 * O mapa usa o ID como chave. O mapa concorrente e o contador atômico
 * permitem que diferentes requisições gravem clientes com IDs distintos.
 */
public class CrmService {

	private static final Map<Long, Cliente> CLIENTES = new ConcurrentHashMap<>();
	private static final Map<String, Long> CPFS = new ConcurrentHashMap<>();
	private static final AtomicLong ULTIMO_ID = new AtomicLong();

	private CrmService() {
		super();
	}

	public static Cliente gravarCliente(String nome, String cpf, Endereco endereco) {
		Objects.requireNonNull(endereco, "Informe o endereço do cliente.");
		long id = ULTIMO_ID.incrementAndGet();
		if (CPFS.putIfAbsent(cpf, id) != null) {
			throw new CpfDuplicadoException(cpf);
		}
		Cliente cliente = new Cliente(id, nome, cpf, endereco);
		CLIENTES.put(cliente.id(), cliente);
		return cliente;
	}

	public static Optional<Cliente> buscarCliente(long id) {
		return Optional.ofNullable(CLIENTES.get(id));
	}

	/** Devolve uma nova lista, ordenada por ID e sem operações de modificação. */
	public static List<Cliente> listarClientes() {
		return CLIENTES.values().stream()
				.sorted(Comparator.comparingLong(Cliente::id))
				.toList();
	}

	public static Optional<Cliente> atualizarCliente(long id, String nome, String cpf, Endereco endereco) {
		Objects.requireNonNull(endereco, "Informe o endereço do cliente.");
		Cliente atual = CLIENTES.get(id);
		if (atual == null) {
			return Optional.empty();
		}
		if (!atual.cpf().equals(cpf) && CPFS.putIfAbsent(cpf, id) != null) {
			throw new CpfDuplicadoException(cpf);
		}
		Cliente atualizado = new Cliente(id, nome, cpf, endereco);
		// replace troca o valor somente se o ID ainda estiver presente, mesmo diante de uma exclusão concorrente.
		if (CLIENTES.replace(id, atualizado) == null) {
			if (!atual.cpf().equals(cpf)) {
				CPFS.remove(cpf, id);
			}
			return Optional.empty();
		}
		if (!atual.cpf().equals(cpf)) {
			CPFS.remove(atual.cpf(), id);
		}
		return Optional.of(atualizado);
	}

	public static boolean excluirCliente(long id) {
		Cliente removido = CLIENTES.remove(id);
		if (removido == null) {
			return false;
		}
		CPFS.remove(removido.cpf(), id);
		return true;
	}
}
