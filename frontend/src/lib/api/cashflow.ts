import { request as clientRequest, requestForm, type Fetcher } from "./core";
import type { InvoiceStatus } from "@backend/shared/cashflow";
import type {
  CashflowClient,
  CashflowDashboardStats,
  CashflowExpense,
  CashflowInvoiceFull,
  CashflowInvoiceSummary,
  CashflowKorStatus,
  CashflowProject,
  CashflowProjectDetail,
  CashflowTradeName,
} from "./types";
import type {
  ClientInput,
  ExpenseInput,
  InvoiceInput,
  ProjectInput,
  TradeNameInput,
} from "@backend/types/cashflow";

export const createCashflowApi = (request: Fetcher) => ({
  tradeNames: {
    list: () => request<CashflowTradeName[]>("/cashflow/trade-names"),
    create: (data: TradeNameInput) => request<CashflowTradeName>("/cashflow/trade-names", { method: "POST", body: JSON.stringify(data) }),
    update: (id: number, data: TradeNameInput) => request<CashflowTradeName>(`/cashflow/trade-names/${id}`, { method: "PUT", body: JSON.stringify(data) }),
    delete: (id: number) => request<{ deleted: boolean }>(`/cashflow/trade-names/${id}`, { method: "DELETE" }),
  },
  clients: {
    list: () => request<CashflowClient[]>("/cashflow/clients"),
    get: (id: number) => request<CashflowClient>(`/cashflow/clients/${id}`),
    create: (data: ClientInput) => request<CashflowClient>("/cashflow/clients", { method: "POST", body: JSON.stringify(data) }),
    update: (id: number, data: ClientInput) => request<CashflowClient>(`/cashflow/clients/${id}`, { method: "PUT", body: JSON.stringify(data) }),
    delete: (id: number) => request<{ deleted: boolean }>(`/cashflow/clients/${id}`, { method: "DELETE" }),
  },
  upload: async (file: File | Blob, fileName?: string) => {
    const formData = new FormData();
    formData.append("file", file, fileName || (file as File).name || "contract.pdf");
    return requestForm<{ filePath: string; originalName: string }>("/cashflow/upload", formData);
  },
  projects: {
    list: (clientId?: number) => {
      const params = new URLSearchParams();
      if (clientId) params.set("clientId", String(clientId));
      const qs = params.toString();
      return request<CashflowProject[]>(`/cashflow/projects${qs ? `?${qs}` : ""}`);
    },
    get: (id: number) => request<CashflowProjectDetail>(`/cashflow/projects/${id}`),
    create: (data: ProjectInput) => request<CashflowProject>("/cashflow/projects", { method: "POST", body: JSON.stringify(data) }),
    update: (id: number, data: ProjectInput) => request<CashflowProject>(`/cashflow/projects/${id}`, { method: "PUT", body: JSON.stringify(data) }),
    delete: (id: number, deleteInvoices?: boolean) => request<{ deleted: boolean }>(`/cashflow/projects/${id}${deleteInvoices ? "?deleteInvoices=true" : ""}`, { method: "DELETE" }),
  },
  invoices: {
    list: (status?: InvoiceStatus, projectId?: number, clientId?: number) => {
      const params = new URLSearchParams();
      if (status) params.set("status", status);
      if (projectId) params.set("projectId", String(projectId));
      if (clientId) params.set("clientId", String(clientId));
      const qs = params.toString();
      return request<CashflowInvoiceSummary[]>(`/cashflow/invoices${qs ? `?${qs}` : ""}`);
    },
    get: (id: number) => request<CashflowInvoiceFull>(`/cashflow/invoices/${id}`),
    nextNumber: () => request<{ invoiceNumber: string }>("/cashflow/invoices/next-number"),
    create: (data: InvoiceInput) => request<CashflowInvoiceFull>("/cashflow/invoices", { method: "POST", body: JSON.stringify(data) }),
    update: (id: number, data: InvoiceInput) => request<CashflowInvoiceFull>(`/cashflow/invoices/${id}`, { method: "PUT", body: JSON.stringify(data) }),
    delete: (id: number) => request<{ deleted: boolean }>(`/cashflow/invoices/${id}`, { method: "DELETE" }),
    markAsPaid: (id: number, datePaid?: number) => request<CashflowInvoiceFull>(`/cashflow/invoices/${id}/paid`, { method: "PATCH", body: datePaid !== undefined ? JSON.stringify({ datePaid }) : undefined }),
    sendEmail: (id: number, data: { to: string; subject: string; message: string; pdfBase64: string; reminder?: boolean }) =>
      request<{ sent: boolean; invoice: CashflowInvoiceFull }>(`/cashflow/invoices/${id}/send-email`, { method: "POST", body: JSON.stringify(data) }),
  },
  expenses: {
    list: (options?: { year?: number; category?: string; tradeNameId?: number }) => {
      const params = new URLSearchParams();
      if (options?.year) params.set("year", String(options.year));
      if (options?.category) params.set("category", options.category);
      if (options?.tradeNameId) params.set("tradeNameId", String(options.tradeNameId));
      const qs = params.toString();
      return request<CashflowExpense[]>(`/cashflow/expenses${qs ? `?${qs}` : ""}`);
    },
    get: (id: number) => request<CashflowExpense>(`/cashflow/expenses/${id}`),
    create: (data: ExpenseInput) => request<CashflowExpense>("/cashflow/expenses", { method: "POST", body: JSON.stringify(data) }),
    update: (id: number, data: ExpenseInput) => request<CashflowExpense>(`/cashflow/expenses/${id}`, { method: "PUT", body: JSON.stringify(data) }),
    delete: (id: number) => request<{ deleted: boolean }>(`/cashflow/expenses/${id}`, { method: "DELETE" }),
  },
  kor: {
    status: () => request<CashflowKorStatus>("/cashflow/kor"),
    choose: (usesKor: boolean) => request<CashflowKorStatus>("/cashflow/kor", { method: "PUT", body: JSON.stringify({ usesKor }) }),
    applyToDrafts: () => request<CashflowKorStatus>("/cashflow/kor/drafts", { method: "POST" }),
  },
  dashboard: (year?: number) => request<CashflowDashboardStats>(year ? `/cashflow/dashboard?year=${year}` : "/cashflow/dashboard"),
});

export const cashflowApi = createCashflowApi(clientRequest);
