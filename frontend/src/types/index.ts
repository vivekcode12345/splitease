// ========== Auth Types ==========
export interface LoginRequest {
    email: string;
    password: string;
}

export interface RegisterRequest {
    name: string;
    email: string;
    password: string;
}

export interface UserInfo {
    id: number;
    name: string;
    email: string;
}

export interface AuthResponse {
    token: string;
    user: UserInfo;
}

// ========== Group Types ==========
export type GroupRole = 'ADMIN' | 'MEMBER';

export interface MemberInfo {
    userId: number;
    name: string;
    email: string;
    role: GroupRole;
    joinedAt: string;
}

export interface GroupResponse {
    id: number;
    name: string;
    description: string | null;
    inviteCode: string;
    createdBy: number;
    createdAt: string;
    updatedAt: string;
    memberCount: number;
    userRole: GroupRole;
    members?: MemberInfo[];
}

export interface CreateGroupRequest {
    name: string;
    description?: string;
}

export interface JoinGroupRequest {
    inviteCode: string;
}

// ========== Expense Types ==========
export type SplitType = 'EQUAL' | 'EXACT' | 'PERCENTAGE';

export interface ExpenseSplitResponse {
    id: number;
    userId: number;
    userName: string;
    owedAmount: string;
    percentage: string | null;
}

export interface ExpenseResponse {
    id: number;
    description: string;
    totalAmount: string;
    splitType: SplitType;
    category: string;
    paidBy: number;
    paidByName: string;
    createdBy: {
        id: number;
        name: string;
    };
    splits: ExpenseSplitResponse[];
    createdAt: string;
    version: number;
    updatedAt: string;
    updatedBy: {
        id: number;
        name: string;
    } | null;
}

export interface CreateExpenseSplitRequest {
    userId: number;
    owedAmount?: number;
    percentage?: number;
}

export interface CreateExpenseRequest {
    description: string;
    totalAmount: number;
    splitType: SplitType;
    category: string;
    paidBy: number;
    splits: CreateExpenseSplitRequest[];
}

export type UpdateExpenseRequest = CreateExpenseRequest & {
    version: number;
};

export interface PageEnvelope<T> {
    content: T[];
    page: number;
    size: number;
    totalElements: number;
    totalPages: number;
}

export interface ExpenseFilters {
    page?: number;
    size?: number;
    sort?: string;
    q?: string;
    category?: string;
    paidBy?: number;
    from?: string;
    to?: string;
    minAmount?: number;
    maxAmount?: number;
}

// ========== Settlement Types ==========
export interface SettlementResponse {
    id: number;
    payerId: number;
    payerName: string;
    payeeId: number;
    payeeName: string;
    amount: string;
    notes: string | null;
    settledAt: string;
}

export interface ActivityResponse {
    id: number;
    type: string;
    entityType: string;
    entityId: number;
    summary: string;
    actor: {
        id: number;
        name: string;
    };
    createdAt: string;
}

export interface CreateSettlementRequest {
    payerId: number;
    payeeId: number;
    amount: string;
    notes?: string;
}

// ========== Balance Types ==========
export interface BalanceResponse {
    userId: number;
    name: string;
    totalPaid: string;
    totalOwed: string;
    netBalance: string;
}

export interface CategorySummaryResponse {
    category: string;
    total: string;
}

export interface BalancesResponse {
    members: BalanceResponse[];
    categorySummary: CategorySummaryResponse[];
}

// ========== Debt Simplification Types ==========
export interface SimplifiedTransactionDto {
    fromUserId: number;
    fromUserName: string;
    toUserId: number;
    toUserName: string;
    amount: string;
}

export interface SimplifiedDebtsResponse {
    groupId: number;
    rawTransactionCount: number;
    simplifiedTransactionCount: number;
    transactionsSaved: number;
    transactions: SimplifiedTransactionDto[];
}

// ========== Error Types ==========
export interface ErrorResponse {
    timestamp: string;
    status: number;
    error: string;
    code: string;
    message: string;
    path: string;
    validationErrors?: Record<string, string>;
}