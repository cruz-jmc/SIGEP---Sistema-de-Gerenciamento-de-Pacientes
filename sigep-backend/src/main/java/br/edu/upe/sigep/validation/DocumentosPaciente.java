package br.edu.upe.sigep.validation;

public final class DocumentosPaciente {
    private DocumentosPaciente() {}

    public static String cpf(String entrada) {
        String numero = normalizar(entrada);
        if (!numero.matches("[0-9]{11}") || repetido(numero)
                || numero.charAt(9) - '0' != digitoCpf(numero, 9)
                || numero.charAt(10) - '0' != digitoCpf(numero, 10)) {
            throw new IllegalArgumentException("CPF inválido.");
        }
        return numero;
    }

    private static int digitoCpf(String numero, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) soma += (numero.charAt(i) - '0') * (tamanho + 1 - i);
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    public static String cns(String entrada) {
        String numero = normalizar(entrada);
        if (!numero.matches("[12789][0-9]{14}") || repetido(numero)) {
            throw new IllegalArgumentException("Cartão SUS inválido.");
        }
        int soma = 0;
        for (int i = 0; i < 15; i++) soma += (numero.charAt(i) - '0') * (15 - i);
        if (soma % 11 != 0) throw new IllegalArgumentException("Cartão SUS inválido.");
        return numero;
    }

    private static String normalizar(String valor) {
        return valor == null ? "" : valor.replaceAll("[ .-]", "");
    }

    private static boolean repetido(String numero) {
        return numero.chars().allMatch(c -> c == numero.charAt(0));
    }
}
