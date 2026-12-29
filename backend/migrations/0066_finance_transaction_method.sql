ALTER TABLE finance_transactions ADD COLUMN method TEXT CHECK (method IS NULL OR method IN (
  'transferForm',
  'terminal',
  'misc',
  'branchTransfer',
  'cashMachine',
  'ideal',
  'wero',
  'directDebit',
  'onlineBanking',
  'branchWithdrawal',
  'transfer',
  'deposit'
));
