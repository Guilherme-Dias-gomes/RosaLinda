package br.com.loja.erp.customer;

final class Cpf {

    private Cpf() {}

    static boolean isValid(String cpf) {
        if (cpf == null || !cpf.matches("\\d{11}") || cpf.chars().distinct().count() == 1) {
            return false;
        }
        return digit(cpf, 9) == cpf.charAt(9) - '0' && digit(cpf, 10) == cpf.charAt(10) - '0';
    }

    private static int digit(String cpf, int len) {
        int sum = 0;
        for (int i = 0; i < len; i++) {
            sum += (cpf.charAt(i) - '0') * (len + 1 - i);
        }
        int r = 11 - (sum % 11);
        return r >= 10 ? 0 : r;
    }
}
