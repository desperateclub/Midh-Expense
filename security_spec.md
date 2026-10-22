# Security Specification — Midh-Expense

## 1. Data Invariants
1. **Strict User Vault Isolation**: Every document in `/users/{userId}` and its subcollections (`transactions`, `friend_ledgers`, `groups`, `group_expenses`, `bills`) belongs exclusively to `userId`. Only an authenticated user with `request.auth.uid == userId` may read, list, create, update, or delete records in their vault.
2. **Identity & Immutable Fields**: Every created document must have `incoming().userId == request.auth.uid` and `incoming().userId == userId`. On update, `userId` and `createdAt` are strictly immutable (`incoming().userId == existing().userId && incoming().createdAt == existing().createdAt`).
3. **Server Timestamp Bound**: All `createdAt` and `updatedAt` fields must be valid Firestore `timestamp` objects satisfying `<= request.time`.
4. **Strict Schema & Size Bounds**: Every string field enforces `.size() <= MAX`, every numeric amount enforces `> 0 && <= 10000000` (or `>= 0` for aggregates), every enum field (`type`, `entryType`, `frequency`) enforces exact allowed values, and every array (`members`) is bounded (`size() >= 1 && size() <= 15`).
5. **Path ID Poisoning Guard**: Single-document operations (`get`, `create`, `update`, `delete`) validate path IDs with `isValidId(id)` matching `^[a-zA-Z0-9_\-]+$` and `.size() <= 128`.

## 2. The "Dirty Dozen" Adversarial Payloads
1. **Unauthenticated Read/Write**: Request with `request.auth == null` on `/users/alice/transactions` -> REJECTED.
2. **Cross-User Vault Read**: Authenticated user `bob` reading `/users/alice/friend_ledgers/entry1` -> REJECTED.
3. **Cross-User List Scraping**: Authenticated user `bob` listing `/users/alice/transactions` -> REJECTED.
4. **Identity Spoofing on Create**: User `alice` writing to `/users/alice/transactions/tx1` with `userId: "bob"` -> REJECTED.
5. **Shadow Update (Ghost Field Injection)**: User `alice` updating `/users/alice/transactions/tx1` with an extra field `isVerified: true` -> REJECTED by `affectedKeys().hasOnly(...)` and `isValidUpiTransaction`.
6. **Immutable Field Tampering**: User `alice` updating `createdAt` or `userId` on an existing ledger entry -> REJECTED.
7. **Negative / Overflow Amount**: Creating a transaction or friend ledger entry with `amount: -500` or `amount: 999999999` -> REJECTED.
8. **Invalid Enum State**: Creating a friend ledger entry with `entryType: "HACKED"` instead of `'OWED_TO_ME'` or `'PAID_OR_SPENT_FOR_ME'` -> REJECTED.
9. **Future Timestamp Spoofing**: Submitting `createdAt` in the future (`> request.time`) or as an integer epoch instead of `Timestamp` -> REJECTED.
10. **Denial-of-Wallet Oversized String**: Submitting a 10,000-character `title` or `friendName` -> REJECTED.
11. **Unbounded Array Injection**: Submitting a group with 100 members in `members` list -> REJECTED (`size() <= 15`).
12. **Explicit Null Type Bypass**: Submitting `title: null` or `amount: null` on update -> REJECTED by `isValid[Entity](incoming())`.
