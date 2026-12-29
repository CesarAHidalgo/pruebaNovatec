export type ProductType = 'SAVINGS_ACCOUNT' | 'CHECKING_ACCOUNT' | 'CDT' | 'CREDIT_CARD' | 'CONSUMER_LOAN';
export type Currency = 'COP' | 'USD';
export interface Product {
  code: string; name: string; type: ProductType; description: string;
  annualRate: number; minimumAmount: number; currency: Currency;
  status: 'ACTIVE' | 'INACTIVE'; version: number;
}
export interface OpeningApplication {
  id: string; customerDocument: string; productCode: string; initialAmount: number;
  currency: Currency; status: 'PENDING' | 'APPROVED' | 'REJECTED';
  rejectionReason: string | null; createdAt: string;
}
export interface Page<T> { content: T[]; number: number; size: number; totalElements: number; totalPages: number; }
export interface ApplicationInput {customerDocument: string; productCode: string; initialAmount: string; currency: Currency;}
export interface ProductInput {
  code: string; name: string; type: ProductType; description: string;
  annualRate: string; minimumAmount: string; currency: Currency; status: 'ACTIVE' | 'INACTIVE';
}
export const TYPES: {value: ProductType; label: string; short: string}[] = [
  {value: 'SAVINGS_ACCOUNT', label: 'Cuenta de ahorros', short: 'AH'},
  {value: 'CHECKING_ACCOUNT', label: 'Cuenta corriente', short: 'CC'},
  {value: 'CDT', label: 'CDT', short: 'CD'},
  {value: 'CREDIT_CARD', label: 'Tarjeta de crédito', short: 'TC'},
  {value: 'CONSUMER_LOAN', label: 'Crédito de consumo', short: 'CR'}
];
export const typeLabel = (type: string) => TYPES.find(t => t.value === type)?.label ?? type;
export const typeShort = (type: string) => TYPES.find(t => t.value === type)?.short ?? 'PR';
export const money = (amount: number, currency: Currency) => new Intl.NumberFormat('es-CO', {
  style: 'currency', currency, maximumFractionDigits: 2
}).format(amount);
export const rate = (amount: number) => new Intl.NumberFormat('es-CO', {maximumFractionDigits: 4}).format(amount);
const STATUS_LABELS: Record<string, string> = {PENDING: 'Pendiente', APPROVED: 'Aprobada', REJECTED: 'Rechazada'};
export const statusLabel = (status: string) => STATUS_LABELS[status] ?? status;
