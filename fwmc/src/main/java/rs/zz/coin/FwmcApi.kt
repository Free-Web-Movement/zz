package rs.zz.coin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * JNI data API against the running fwmc node.
 *
 * Every method returns the raw JSON string produced by the Rust side, e.g.
 * `{"success":true,...}` or `{"success":false,"error":"..."}`. Calls block on
 * the node's async runtime internally, so they run on [Dispatchers.IO].
 *
 * The node must have been started via [FwmcNode.start] first; otherwise every
 * call returns a "node not running" error object.
 */
object FwmcApi {

    /** Dashboard payload (tick/epoch/witness/connections/nodes/seeds/balance). */
    suspend fun getData(): String = io { apiGetData() }

    /** Raw P2P connection list with local/remote endpoints. */
    suspend fun getConnections(): String = io { apiGetConnections() }

    /** Balance + recent transactions for one address. */
    suspend fun getAddressInfo(address: String): String =
        io { apiGetAddressInfo(address) }

    /** Balance of one address (raw scaled integer). */
    suspend fun getBalance(address: String): String =
        io { apiGetBalance(address) }

    /** Contact list merged with registry nodes. */
    suspend fun getContacts(): String = io { apiGetContacts() }

    suspend fun addContact(name: String, address: String): String =
        io { apiAddContact(name, address) }

    suspend fun deleteContact(address: String): String =
        io { apiDeleteContact(address) }

    /** Conversation summaries (last message + unread count). */
    suspend fun getConversations(): String = io { apiGetConversations() }

    /** Chat history with one contact (marks as read). */
    suspend fun getChatMessages(contact: String): String =
        io { apiGetChatMessages(contact) }

    suspend fun sendChat(to: String, message: String): String =
        io { apiSendChat(to, message) }

    suspend fun getGroups(): String = io { apiGetGroups() }

    /** 群操作链头：last_hash 为最新操作 hash，last_create_hash 为最近一次建群产生的 hash。 */
    suspend fun getGroupOpHead(): String = io { apiGetGroupOpHead() }

    suspend fun upsertGroup(
        groupId: String,
        name: String,
        description: String = "",
        avatarPath: String = "",
        membersCsv: String = "",
        preHash: String = "",
    ): String = io { apiUpsertGroup(groupId, name, description, avatarPath, membersCsv, preHash) }

    suspend fun deleteGroup(groupId: String): String = io { apiDeleteGroup(groupId) }

    suspend fun addGroupMember(groupId: String, memberAddr: String, role: String = "member"): String =
        io { apiAddGroupMember(groupId, memberAddr, role) }

    suspend fun removeGroupMember(groupId: String, memberAddr: String): String =
        io { apiRemoveGroupMember(groupId, memberAddr) }

    suspend fun banGroupMember(groupId: String, memberAddr: String): String =
        io { apiBanGroupMember(groupId, memberAddr) }

    suspend fun setGroupAdmin(groupId: String, memberAddr: String, admin: Boolean): String =
        io { apiSetGroupAdmin(groupId, memberAddr, admin) }

    suspend fun inviteGroupMember(groupId: String, memberAddr: String): String =
        io { apiInviteGroupMember(groupId, memberAddr) }

    suspend fun decideGroupInvite(groupId: String, ownerAddr: String, approve: Boolean): String =
        io { apiDecideGroupInvite(groupId, ownerAddr, approve) }

    suspend fun uploadGroupAvatar(groupId: String, base64Data: String): String =
        io { apiUploadGroupAvatar(groupId, base64Data) }

    suspend fun getGroupMessages(groupId: String): String =
        io { apiGetGroupMessages(groupId) }

    suspend fun sendGroupMessage(groupId: String, message: String): String =
        io { apiSendGroupMessage(groupId, message) }

    suspend fun getGroupJoinRequests(groupId: String): String =
        io { apiGetGroupJoinRequests(groupId) }

    suspend fun requestJoinGroup(groupId: String, ownerAddr: String): String =
        io { apiRequestJoinGroup(groupId, ownerAddr) }

    suspend fun decideGroupJoin(groupId: String, memberAddr: String, approve: Boolean): String =
        io { apiDecideGroupJoin(groupId, memberAddr, approve) }

    suspend fun leaveGroup(groupId: String): String =
        io { apiLeaveGroup(groupId) }

    suspend fun getProfile(address: String = ""): String =
        io { apiGetProfile(address) }

    suspend fun saveProfile(profileJson: String): String =
        io { apiSaveProfile("", profileJson) }

    /** 保存指定帐号（或空串=当前帐号）的资料。 */
    suspend fun saveProfileFor(accountId: String, profileJson: String): String =
        io { apiSaveProfile(accountId, profileJson) }

    /** 上传指定帐号（或空串=当前帐号）的头像。 */
    suspend fun setAvatarFor(accountId: String, data: ByteArray): String =
        io { apiSetAvatarFor(accountId, data) }

    /** 生成二维码矩阵（返回 width + 0/1 位串）。 */
    suspend fun qrMatrix(data: String): String = io { apiQrMatrix(data) }


    suspend fun transfer(to: String, amount: Long): String =
        io { apiTransfer(to, amount) }

    /** Witness ring snapshot (active / locked / entries). */
    suspend fun getWitness(): String = io { apiGetWitness() }

    /** Registry nodes with IP classification. */
    suspend fun getNodes(): String = io { apiGetNodes() }

    /** Known seed nodes. */
    suspend fun getSeeds(): String = io { apiGetSeeds() }

    /** Resource weights (IP counts, witness eligibility, composite weight). */
    suspend fun getWeights(): String = io { apiGetWeights() }

    /** Genesis allocation data (total supply, initial allocations, etc.). */
    suspend fun getGenesis(): String = io { apiGetGenesis() }

    // ---- 账本浏览（与网页 `/api/ledger/*` 同一份 JSON 契约）----

    /** 账本概览：交易/发币/见证环计数、最新 epoch / 区块、本人余额。 */
    suspend fun getLedgerSummary(address: String = ""): String =
        io { apiGetLedgerSummary(address) }

    /** 交易分页；`address` 非空时只看该地址相关的交易，`epoch >= 0` 时只看该纪元内部交易（<0 = 全部）。 */
    suspend fun getLedgerTransactions(
        address: String = "",
        page: Int = 1,
        perPage: Int = 20,
        epoch: Long = -1L,
    ): String = io { apiGetLedgerTransactions(address, page, perPage, epoch) }

    /** epoch 列表（按 day 倒序）。 */
    suspend fun getLedgerEpochs(limit: Int = 50): String =
        io { apiGetLedgerEpochs(limit) }

    /** 发币明细；`epoch <= 0` 表示全部。 */
    suspend fun getLedgerRewards(epoch: Long = 0, limit: Int = 50): String =
        io { apiGetLedgerRewards(epoch, limit) }

    /** 分配明细（含权重与链式 hash）；`epoch <= 0` 表示全部。 */
    suspend fun getLedgerAllocations(epoch: Long = 0, limit: Int = 50): String =
        io { apiGetLedgerAllocations(epoch, limit) }

    /** 全网地址币量排名（标记本人 `is_me`）。 */
    suspend fun getLedgerBalances(limit: Int = 50): String =
        io { apiGetLedgerBalances(limit) }

    /** 区块链（一个 epoch 一个区块）。 */
    suspend fun getLedgerBlocks(limit: Int = 50): String =
        io { apiGetLedgerBlocks(limit) }

    /** 按 epoch 精确查询区块（含完整交易详情）。 */
    suspend fun getLedgerBlockEpoch(epoch: Long): String =
        io { apiGetLedgerBlockEpoch(epoch) }

    /** tick 记录；`epoch <= 0` 表示全部。 */
    suspend fun getLedgerTicks(epoch: Long = 0, limit: Int = 100): String =
        io { apiGetLedgerTicks(epoch, limit) }

    /** 见证环：活动/锁定环 + 历史静态环 + 逐 tick 见证记录。 */
    suspend fun getLedgerRings(epoch: Long = 0, limit: Int = 50): String =
        io { apiGetLedgerRings(epoch, limit) }

    /** Get all fwmc config values. */
    suspend fun getConfig(): String = io { apiGetConfig() }

    /** Set fwmc config values (JSON body). */
    suspend fun setConfig(jsonBody: String): String = io { apiSetConfig(jsonBody) }

    /**
     * 纪元运行模式：`tickMs > 0` 启用测试模式（每 tick 的真实毫秒数），
     * `tickMs <= 0` 为生产模式（真实 15 分钟/tick）。**必须在启动/重启节点前调用**。
     */
    fun setTimeSim(tickMs: Long) {
        apiSetTimeSim(tickMs)
    }

    /** 查询当前时间仿真状态：`{ success, enabled, tick_ms }`。 */
    suspend fun getTimeSim(): String = io { apiGetTimeSim() }

    /**
     * 测试模式下 TICK 的初始值（0..96-1），达到 96 时发 EPOCH_NEW。
     * **必须在启动/重启节点前调用**；生产模式忽略。
     */
    fun setStartTick(tick: Long) {
        apiSetStartTick(tick)
    }

    suspend fun setLang(code: String): String = io { apiSetLang(code) }

    /** Add a seed server (ip, port); persists and connects immediately. */
    suspend fun addSeed(ip: String, port: Int): String =
        io { apiAddSeed(ip, port) }

    /** Delete a seed server by (ip, port). */
    suspend fun deleteSeed(ip: String, port: Int): String =
        io { apiDeleteSeed(ip, port) }

    /**
     * 清除钱包与 profile 之外的全部本地数据（链数据、种子、聊天、联系人等）。
     * 调用前须停止节点；清除后种子为空、无网络连接。
     */
    suspend fun clearAllExceptWalletAndProfile(): String =
        io { apiClearAllExceptWalletAndProfile() }

    /** Upload the local avatar image (JPEG/PNG bytes). */
    suspend fun setAvatar(image: ByteArray): String =
        io { apiSetAvatar(image) }

    /** Set local data dir (accounts/wallets root); call once at app start. */
    fun initDataDir(dir: String) {
        apiInitDataDir(dir)
    }

    /** List local accounts (id/name). */
    suspend fun listAccounts(): String = io { apiListAccounts() }

    /** Currently logged-in account, if any. */
    suspend fun currentAccount(): String = io { apiCurrentAccount() }

    /** Create a local account (temp numeric id + password); auto-login. */
    /** 创建帐号 = 创建钱包（含默认 Profile），language 为 bip39 语言代号（如 chinese_simplified / english）。 */
    suspend fun createAccount(name: String, password: String): String =
        io { apiCreateAccount(name, password) }

    /** Login with account id + password. */
    suspend fun login(id: String, password: String): String =
        io { apiLogin(id, password) }

    suspend fun logout(): String = io { apiLogout() }

    /** Delete an account; wallets are not affected. */
    suspend fun deleteAccount(id: String): String = io { apiDeleteAccount(id) }
    suspend fun renameAccount(id: String, name: String): String = io { apiRenameAccount(id, name) }
    suspend fun changePassword(id: String, oldPw: String, newPw: String): String = io { apiChangePassword(id, oldPw, newPw) }

    /** List wallets: bound primary first, then local wallets. */
    suspend fun listWallets(): String = io { apiListWallets() }

    /** Create a wallet (random keypair); language = bip39 wordlist (english/chinese_simplified/...). Returns mnemonic for backup. */
    suspend fun createWallet(name: String, language: String = "english"): String =
        io { apiCreateWallet(name, language) }

    /** Restore/import a wallet from a BIP39 mnemonic phrase. */
    suspend fun importWallet(name: String, language: String, phrase: String): String =
        io { apiImportWallet(name, language, phrase) }

    /** Export a wallet's BIP39 mnemonic phrase (password required if set). */
    suspend fun exportWalletMnemonic(name: String, password: String = ""): String =
        io { apiExportWalletMnemonic(name, password) }

    /** Save the mnemonic backup file into users/<address>/mnemonic.txt. */
    suspend fun saveWalletMnemonic(name: String): String =
        io { apiSaveWalletMnemonic(name) }

    /** Delete the locally stored mnemonic (wallet keeps working with its keys). */
    suspend fun deleteWalletMnemonic(name: String): String =
        io { apiDeleteWalletMnemonic(name) }

    /** Check whether a TCP port is free on 0.0.0.0. */
    suspend fun checkPort(port: Int): String = io { apiCheckPort(port) }

    /** Delete a non-bound wallet by name. */
    suspend fun deleteWallet(name: String): String = io { apiDeleteWallet(name) }

    /** Bind wallet as node primary (effective after node restart). */
    /** Bind a wallet; password is required only when the wallet has one. */
    suspend fun bindWallet(name: String, password: String = ""): String =
        io { apiBindWalletWithPassword(name, password) }

    private suspend inline fun io(crossinline block: () -> String): String =
        withContext(Dispatchers.IO) { block().ifEmpty { """{"success":false,"error":"empty"}""" } }

    // ---- JNI ----
    private external fun apiGetData(): String
    private external fun apiGetConnections(): String
    /** 立即向公网服务器节点同步一次全量数据（与 5 分钟周期节拍共用核心 API）。 */
    suspend fun sync(): String = io { apiSync() }

    private external fun apiSync(): String
    private external fun apiGetAddressInfo(address: String): String
    private external fun apiGetBalance(address: String): String
    private external fun apiGetContacts(): String
    private external fun apiAddContact(name: String, address: String): String
    private external fun apiDeleteContact(address: String): String
    private external fun apiGetConversations(): String
    private external fun apiGetChatMessages(contact: String): String
    private external fun apiSendChat(to: String, message: String): String
    private external fun apiGetProfile(address: String): String
    private external fun apiSaveProfile(address: String, jsonBody: String): String
    private external fun apiTransfer(to: String, amount: Long): String
    private external fun apiGetWitness(): String
    private external fun apiGetNodes(): String
    private external fun apiGetSeeds(): String
    private external fun apiGetWeights(): String
    private external fun apiGetGenesis(): String
    private external fun apiGetLedgerSummary(address: String): String
    private external fun apiGetLedgerTransactions(address: String, page: Int, perPage: Int, epoch: Long): String
    private external fun apiGetLedgerEpochs(limit: Int): String
    private external fun apiGetLedgerRewards(epoch: Long, limit: Int): String
    private external fun apiGetLedgerAllocations(epoch: Long, limit: Int): String
    private external fun apiGetLedgerBalances(limit: Int): String
    private external fun apiGetLedgerBlocks(limit: Int): String
    private external fun apiGetLedgerBlockEpoch(epoch: Long): String
    private external fun apiGetLedgerTicks(epoch: Long, limit: Int): String
    private external fun apiGetLedgerRings(epoch: Long, limit: Int): String
    private external fun apiGetConfig(): String
    private external fun apiSetConfig(jsonBody: String): String
    private external fun apiSetTimeSim(tickMs: Long): String
    private external fun apiGetTimeSim(): String
    private external fun apiSetStartTick(tick: Long): String
    private external fun apiSetLang(code: String): String
    private external fun apiAddSeed(ip: String, port: Int): String
    private external fun apiDeleteSeed(ip: String, port: Int): String
    private external fun apiClearAllExceptWalletAndProfile(): String
    private external fun apiSetAvatar(image: ByteArray): String
    private external fun apiSetAvatarFor(address: String, image: ByteArray): String
    private external fun apiQrMatrix(data: String): String
    private external fun apiInitDataDir(dir: String): String
    private external fun apiListAccounts(): String
    private external fun apiCurrentAccount(): String
    private external fun apiCreateAccount(name: String, password: String): String
    private external fun apiLogin(id: String, password: String): String
    private external fun apiLogout(): String
    private external fun apiDeleteAccount(id: String): String
    private external fun apiRenameAccount(id: String, name: String): String
    private external fun apiChangePassword(id: String, oldPw: String, newPw: String): String
    private external fun apiListWallets(): String
    private external fun apiCreateWallet(name: String, language: String): String
    private external fun apiImportWallet(name: String, language: String, phrase: String): String
    private external fun apiExportWalletMnemonic(name: String, password: String): String
    private external fun apiSaveWalletMnemonic(name: String): String
    private external fun apiDeleteWalletMnemonic(name: String): String
    private external fun apiCheckPort(port: Int): String
    private external fun apiDeleteWallet(name: String): String
    private external fun apiBindWallet(name: String): String
    private external fun apiBindWalletWithPassword(name: String, password: String): String
    private external fun apiGetGroups(): String
    private external fun apiGetGroupOpHead(): String
    private external fun apiUpsertGroup(
        groupId: String,
        name: String,
        description: String,
        avatarPath: String,
        membersCsv: String,
        preHash: String,
    ): String
    private external fun apiDeleteGroup(groupId: String): String
    private external fun apiAddGroupMember(groupId: String, memberAddr: String, role: String): String
    private external fun apiRemoveGroupMember(groupId: String, memberAddr: String): String
    private external fun apiBanGroupMember(groupId: String, memberAddr: String): String
    private external fun apiSetGroupAdmin(groupId: String, memberAddr: String, admin: Boolean): String
    private external fun apiInviteGroupMember(groupId: String, memberAddr: String): String
    private external fun apiDecideGroupInvite(groupId: String, ownerAddr: String, approve: Boolean): String
    private external fun apiUploadGroupAvatar(groupId: String, base64Data: String): String
    private external fun apiGetGroupMessages(groupId: String): String
    private external fun apiSendGroupMessage(groupId: String, message: String): String
    private external fun apiGetGroupJoinRequests(groupId: String): String
    private external fun apiRequestJoinGroup(groupId: String, ownerAddr: String): String
    private external fun apiDecideGroupJoin(groupId: String, memberAddr: String, approve: Boolean): String
    private external fun apiLeaveGroup(groupId: String): String

    init {
        System.loadLibrary("fwmc")
    }
}
