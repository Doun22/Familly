package fr.familly.app.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import fr.familly.app.R
import fr.familly.app.domain.ShoppingCategories
import fr.familly.app.model.Family
import fr.familly.app.model.Invite
import fr.familly.app.model.ListType
import fr.familly.app.model.Member
import fr.familly.app.model.Role
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

/** État de connexion de l'application. */
sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class NoFamily(val uid: String, val displayName: String) : SessionState
    data class Ready(val uid: String, val family: Family) : SessionState {
        val me: Member? get() = family.members[uid]
        val role: Role get() = me?.role ?: Role.CHILD
        val isParent get() = role == Role.PARENT
    }
}

val MEMBER_COLORS = listOf(0xFF1E88E5, 0xFFE53935, 0xFF43A047, 0xFF8E24AA, 0xFFFB8C00, 0xFF00897B, 0xFFD81B60)

open class SessionRepository(private val context: Context) {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    val currentUid: String? get() = auth.currentUser?.uid

    private fun authFlow(): Flow<FirebaseUser?> = callbackFlow {
        val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: Flow<SessionState> = authFlow().flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(SessionState.SignedOut)
        docFlow("users/${user.uid}").flatMapLatest { userDoc ->
            val fid = userDoc?.getString("familyId")
            if (fid.isNullOrEmpty()) {
                flowOf(SessionState.NoFamily(user.uid, user.displayName.orEmpty()))
            } else {
                docFlow("families/$fid").map { famDoc ->
                    val family = famDoc?.takeIf { it.exists() }?.toFamily()
                    if (family == null || user.uid !in family.members) {
                        SessionState.NoFamily(user.uid, user.displayName.orEmpty())
                    } else {
                        SessionState.Ready(user.uid, family)
                    }
                }
            }
        }
    }

    private fun docFlow(path: String) = callbackFlow {
        val reg = db.document(path).addSnapshotListener { snap, err ->
            if (err != null) trySend(null) else trySend(snap)
        }
        awaitClose { reg.remove() }
    }

    /** Connexion avec le compte Google du téléphone. */
    suspend fun signInWithGoogle(activityContext: Context) {
        val option = GetSignInWithGoogleOption.Builder(context.getString(R.string.default_web_client_id)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = CredentialManager.create(activityContext).getCredential(activityContext, request)
        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            error("Type d'identifiant inattendu")
        }
        val google = GoogleIdTokenCredential.createFrom(cred.data)
        auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
    }

    fun signOut() = auth.signOut()

    /** Crée la famille avec un agenda et deux listes de départ. */
    suspend fun createFamily(familyName: String, myName: String) {
        val user = auth.currentUser ?: error("Non connecté")
        val famRef = db.collection("families").document()
        val me = mapOf("name" to myName, "role" to "parent", "color" to MEMBER_COLORS[0])
        famRef.set(
            mapOf("name" to familyName, "members" to mapOf(user.uid to me), "createdBy" to user.uid,
                "createdAt" to System.currentTimeMillis(), "categoryOverrides" to emptyMap<String, String>()),
        ).await()
        val now = System.currentTimeMillis()
        val batch = db.batch()
        batch.set(famRef.collection("calendars").document(),
            mapOf("name" to "Famille", "color" to 0xFF3F51B5, "source" to "app", "ownerUid" to "",
                "deviceCalendarId" to 0L, "childAccess" to emptyList<String>()))
        batch.set(famRef.collection("lists").document(),
            mapOf("name" to "Courses", "type" to ListType.SHOPPING.key, "childAccess" to emptyList<String>(),
                "storeOrder" to ShoppingCategories.defaultOrder, "createdBy" to user.uid, "createdAt" to now))
        batch.set(famRef.collection("lists").document(),
            mapOf("name" to "À faire", "type" to ListType.TODO.key, "childAccess" to emptyList<String>(),
                "storeOrder" to emptyList<String>(), "createdBy" to user.uid, "createdAt" to now + 1))
        batch.set(db.document("users/${user.uid}"),
            mapOf("familyId" to famRef.id, "name" to myName), SetOptions.merge())
        batch.commit().await()
    }

    /** Rejoint une famille avec le code d'invitation donné par un parent. */
    suspend fun joinFamily(rawCode: String, myName: String) {
        val user = auth.currentUser ?: error("Non connecté")
        val code = rawCode.trim().uppercase().replace(" ", "")
        val inv = db.document("invites/$code").get().await()
        if (!inv.exists()) throw IllegalArgumentException("Code inconnu. Vérifie les lettres.")
        val fid = inv.getString("familyId").orEmpty()
        val role = inv.getString("role") ?: "child"
        val expires = (inv.get("expiresAt") as? Number)?.toLong() ?: 0
        if (expires < System.currentTimeMillis()) throw IllegalArgumentException("Ce code a expiré. Demande un nouveau code.")
        val color = MEMBER_COLORS[(user.uid.hashCode() and 0x7fffffff) % MEMBER_COLORS.size]
        db.document("families/$fid").update(
            "members.${user.uid}",
            mapOf("name" to myName, "role" to role, "color" to color, "inviteCode" to code),
        ).await()
        db.document("users/${user.uid}").set(mapOf("familyId" to fid, "name" to myName), SetOptions.merge()).await()
    }

    suspend fun createInvite(familyId: String, role: Role): Invite {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        val code = (1..6).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
        val expires = System.currentTimeMillis() + 7L * 24 * 3600 * 1000
        db.document("invites/$code").set(
            mapOf("familyId" to familyId, "role" to role.key, "expiresAt" to expires, "createdBy" to currentUid),
        ).await()
        return Invite(code, familyId, role, expires)
    }

    suspend fun updateMember(familyId: String, uid: String, name: String? = null, role: Role? = null, color: Long? = null) {
        val updates = buildMap<String, Any> {
            name?.let { put("members.$uid.name", it) }
            role?.let { put("members.$uid.role", it.key) }
            color?.let { put("members.$uid.color", it) }
        }
        if (updates.isNotEmpty()) db.document("families/$familyId").update(updates).await()
    }

    suspend fun removeMember(familyId: String, uid: String) {
        db.document("families/$familyId").update("members.$uid", FieldValue.delete()).await()
    }
}
