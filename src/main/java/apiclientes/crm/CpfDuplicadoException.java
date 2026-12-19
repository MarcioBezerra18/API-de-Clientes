package apiclientes.crm;

public class CpfDuplicadoException extends RuntimeException {
	public CpfDuplicadoException(String cpf) {
		super("CPF já cadastrado: " + cpf + ".");
	}
}
