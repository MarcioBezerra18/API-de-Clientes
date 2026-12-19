package apiclientes.cep;

/** Falha na comunicação com o ViaCEP ou no formato da resposta recebida. A camada HTTP responde com 502. */
public class ViaCepException extends IllegalStateException {
	public ViaCepException(String mensagem) {
		super(mensagem);
	}

	public ViaCepException(String mensagem, Throwable causa) {
		super(mensagem, causa);
	}
}
