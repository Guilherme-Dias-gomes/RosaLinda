// Contratos da API (espelham os DTOs do backend). Valores monetarios chegam como number
// ja calculados pelo backend, que e a autoridade financeira; o frontend so formata.

export type Role = 'ADMIN' | 'VENDEDOR';

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ApiError {
  status: number;
  code: string;
  message: string;
  fields?: { field: string; message: string }[];
}

export interface Me {
  id: number;
  name: string;
  email: string;
  role: Role;
}

export interface User extends Me {
  active: boolean;
  createdAt: string;
}

export interface Customer {
  id: number;
  name: string;
  phone: string | null;
  email: string | null;
  cpf: string | null;
  address: string | null;
  notes: string | null;
  active: boolean;
  createdAt: string;
}

export interface CustomerListItem {
  id: number;
  name: string;
  phone: string | null;
  email: string | null;
  active: boolean;
  balance: number;
  overdueAmount: number;
}

export interface CustomerBalance {
  customerId: number;
  totalPurchased: number;
  totalPaid: number;
  balance: number;
  overdueAmount: number;
  openInstallments: number;
  overdueInstallments: number;
  lastPurchaseAt: string | null;
  lastPaymentAt: string | null;
}

export interface Installment {
  installmentId: number;
  saleId: number;
  saleNumber: number;
  customerId: number | null;
  customerName: string | null;
  number: number;
  dueDate: string;
  amount: number;
  paid: number;
  remaining: number;
  overdue: boolean;
  daysOverdue: number;
}

export interface SaleDebt {
  saleId: number;
  saleNumber: number;
  date: string;
  total: number;
  paid: number;
  remaining: number;
  installments: Installment[];
}

export interface DebtStatement {
  summary: CustomerBalance;
  sales: SaleDebt[];
  generatedOn: string;
}

export interface Category {
  id: number;
  name: string;
  active: boolean;
}

export interface Product {
  id: number;
  sku: string;
  barcode: string | null;
  name: string;
  categoryId: number;
  categoryName: string;
  brand: string | null;
  description: string | null;
  variationGroup: string | null;
  size: string | null;
  color: string | null;
  costPrice: number | null;
  salePrice: number;
  stockQuantity: number;
  minStock: number;
  lowStock: boolean;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export type MovementType =
  | 'ENTRADA' | 'SAIDA_VENDA' | 'ESTORNO_CANCELAMENTO' | 'AJUSTE_POSITIVO' | 'AJUSTE_NEGATIVO' | 'DEVOLUCAO';

export interface StockMovement {
  id: number;
  productId: number;
  productName: string;
  productSku: string;
  type: MovementType;
  quantity: number;
  balanceAfter: number;
  reason: string | null;
  saleId: number | null;
  userId: number;
  userName: string;
  createdAt: string;
}

export type PaymentMethod = 'DINHEIRO' | 'PIX' | 'DEBITO' | 'CREDITO';
export type FinancialStatus = 'PAGA' | 'PARCIAL' | 'PENDENTE' | 'CANCELADA';
export type SaleStatus = 'OPEN' | 'CONFIRMED' | 'CANCELLED';

export interface SaleSummary {
  id: number;
  number: number;
  customerId: number | null;
  customerName: string | null;
  userId: number;
  userName: string;
  status: SaleStatus;
  financialStatus: FinancialStatus;
  total: number;
  paid: number;
  remaining: number;
  date: string;
}

export interface SaleItem {
  id: number;
  productId: number;
  productName: string;
  sku: string;
  quantity: number;
  unitPrice: number;
  total: number;
}

export interface SaleDetail {
  summary: SaleSummary;
  subtotal: number;
  discount: number;
  notes: string | null;
  cancelledAt: string | null;
  cancelReason: string | null;
  cancelledByName: string | null;
  items: SaleItem[];
  installments: Installment[];
}

export interface SaleRequest {
  customerId: number | null;
  items: { productId: number; quantity: number }[];
  discount: number;
  paidNow: number;
  paymentMethod: PaymentMethod | null;
  installments: number;
  firstDueDate: string | null;
  expectedTotal: number;
  notes: string | null;
}

export interface Payment {
  id: number;
  customerId: number | null;
  customerName: string | null;
  saleId: number | null;
  saleNumber: number | null;
  amount: number;
  method: PaymentMethod;
  status: 'CONFIRMED' | 'REVERSED';
  paidAt: string;
  userId: number;
  userName: string;
  notes: string | null;
  reversedAt: string | null;
  reversalReason: string | null;
  allocations: { installmentId: number; saleId: number; saleNumber: number; installmentNumber: number; amount: number }[];
  customerBalanceAfter: number | null;
}

export interface Debtor {
  customerId: number;
  customerName: string;
  phone: string | null;
  balance: number;
  overdueAmount: number;
  oldestDueDate: string | null;
}

export type ExpenseStatus = 'PENDENTE' | 'PAGA' | 'CANCELADA';
export type ExpenseMethod = 'DINHEIRO' | 'PIX' | 'DEBITO' | 'CREDITO' | 'BOLETO' | 'TRANSFERENCIA';

export interface Expense {
  id: number;
  description: string;
  categoryId: number;
  categoryName: string;
  amount: number;
  competenceDate: string;
  dueDate: string;
  paidDate: string | null;
  paymentMethod: ExpenseMethod | null;
  status: ExpenseStatus;
  overdue: boolean;
  notes: string | null;
  createdAt: string;
}

export interface Dashboard {
  from: string;
  to: string;
  revenue: number;
  received: number;
  salesCount: number;
  averageTicket: number;
  totalReceivable: number;
  debtorsCount: number;
  overdueInstallments: number;
  overdueAmount: number;
  lowStockProducts: number;
  outOfStockProducts: number;
  latestSales: SaleSummary[];
  daily: { date: string; revenue: number; received: number }[];
}

export interface ReportInfo {
  type: string;
  title: string;
  description: string;
}

export interface ReportTable {
  type: string;
  title: string;
  description: string;
  columns: { key: string; label: string; kind: 'text' | 'money' | 'int' | 'date' | 'datetime' }[];
  rows: (string | number | null)[][];
  totals: Record<string, number>;
  truncated: boolean;
}

export const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = {
  DINHEIRO: 'Dinheiro',
  PIX: 'PIX',
  DEBITO: 'Cartão de débito',
  CREDITO: 'Cartão de crédito',
};

export const EXPENSE_METHOD_LABELS: Record<ExpenseMethod, string> = {
  ...PAYMENT_METHOD_LABELS,
  BOLETO: 'Boleto',
  TRANSFERENCIA: 'Transferência',
};

export const MOVEMENT_LABELS: Record<MovementType, string> = {
  ENTRADA: 'Entrada',
  SAIDA_VENDA: 'Saída (venda)',
  ESTORNO_CANCELAMENTO: 'Estorno (cancelamento)',
  AJUSTE_POSITIVO: 'Ajuste +',
  AJUSTE_NEGATIVO: 'Ajuste −',
  DEVOLUCAO: 'Devolução',
};
