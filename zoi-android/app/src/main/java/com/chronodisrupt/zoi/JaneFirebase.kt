package com.chronodisrupt.zoi

import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions

data class JaneCloudMessage(val role: String, val content: String)
data class JaneCloudConversation(
    val id: String,
    val title: String,
    val messages: List<JaneCloudMessage>,
    val updatedAt: Long
)

object JaneFirebase {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    fun ensureGuest(onComplete: (FirebaseUser?, Exception?) -> Unit) {
        val current = auth.currentUser
        if (current != null) {
            saveProfile(current)
            onComplete(current, null)
            return
        }
        auth.signInAnonymously()
            .addOnSuccessListener { result ->
                val user = result.user
                if (user != null) saveProfile(user)
                onComplete(user, null)
            }
            .addOnFailureListener { error -> onComplete(null, error) }
    }

    fun registerOrLink(
        displayName: String,
        email: String,
        password: String,
        onComplete: (FirebaseUser?, Exception?) -> Unit
    ) {
        val credential = EmailAuthProvider.getCredential(email.trim(), password)
        val current = auth.currentUser
        val task = if (current?.isAnonymous == true) {
            current.linkWithCredential(credential)
        } else {
            auth.createUserWithEmailAndPassword(email.trim(), password)
        }
        task.addOnSuccessListener { result ->
            val user = result.user
            if (user == null) {
                onComplete(null, IllegalStateException("Firebase did not return the new account."))
                return@addOnSuccessListener
            }
            val cleanName = displayName.trim()
            if (cleanName.isNotEmpty()) {
                user.updateProfile(
                    com.google.firebase.auth.UserProfileChangeRequest.Builder()
                        .setDisplayName(cleanName)
                        .build()
                ).addOnCompleteListener {
                    saveProfile(user)
                    sendEmailVerification { error ->
                        onComplete(if (error == null) user else null, error)
                    }
                }
            } else {
                saveProfile(user)
                sendEmailVerification { error ->
                    onComplete(if (error == null) user else null, error)
                }
            }
        }.addOnFailureListener { error ->
            onComplete(null, error)
        }
    }

    fun signIn(email: String, password: String, onComplete: (FirebaseUser?, Exception?) -> Unit) {
        auth.signInWithEmailAndPassword(email.trim(), password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user != null) saveProfile(user)
                onComplete(user, null)
            }
            .addOnFailureListener { error -> onComplete(null, error) }
    }

    fun sendPasswordReset(email: String, onComplete: (Exception?) -> Unit) {
        auth.sendPasswordResetEmail(email.trim())
            .addOnSuccessListener { onComplete(null) }
            .addOnFailureListener { onComplete(it) }
    }

    fun signInWithGoogle(
        idToken: String,
        onComplete: (FirebaseUser?, Exception?) -> Unit
    ) {
        val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
        val current = auth.currentUser
        val task = if (current?.isAnonymous == true) {
            current.linkWithCredential(credential)
        } else {
            auth.signInWithCredential(credential)
        }
        task.addOnSuccessListener { result ->
            val user = result.user
            if (user == null) {
                onComplete(null, IllegalStateException("Google sign-in returned no user."))
            } else {
                saveProfile(user)
                onComplete(user, null)
            }
        }.addOnFailureListener { error ->
            // If this Google account already belongs to another Jane account,
            // sign in to that existing account instead of leaving the user stuck.
            if (current?.isAnonymous == true &&
                error is com.google.firebase.auth.FirebaseAuthUserCollisionException
            ) {
                auth.signInWithCredential(credential)
                    .addOnSuccessListener { result ->
                        val user = result.user
                        if (user != null) saveProfile(user)
                        onComplete(user, null)
                    }
                    .addOnFailureListener { signInError -> onComplete(null, signInError) }
            } else {
                onComplete(null, error)
            }
        }
    }

    fun sendEmailVerification(onComplete: (Exception?) -> Unit) {
        val user = auth.currentUser
        if (user == null || user.isAnonymous) {
            onComplete(IllegalStateException("Sign in with an email account first."))
            return
        }
        if (user.isEmailVerified) {
            onComplete(null)
            return
        }
        user.sendEmailVerification()
            .addOnSuccessListener { onComplete(null) }
            .addOnFailureListener { onComplete(it) }
    }

    fun signOutToGuest(onComplete: (FirebaseUser?, Exception?) -> Unit) {
        auth.signOut()
        ensureGuest(onComplete)
    }

    fun deleteAccount(
        password: String,
        onComplete: (Boolean, Exception?) -> Unit
    ) {
        val user = auth.currentUser
        val email = user?.email
        if (user == null || user.isAnonymous || email.isNullOrBlank()) {
            onComplete(false, IllegalStateException("A registered email account is required."))
            return
        }

        val credential = EmailAuthProvider.getCredential(email, password)
        user.reauthenticate(credential)
            .addOnSuccessListener { deleteUserDataAndAuth(user, onComplete) }
            .addOnFailureListener { onComplete(false, it) }
    }

    fun deleteGuestAccount(onComplete: (Boolean, Exception?) -> Unit) {
        val user = auth.currentUser
        if (user == null || !user.isAnonymous) {
            onComplete(false, IllegalStateException("A guest session is required."))
            return
        }
        deleteUserDataAndAuth(user, onComplete)
    }

    private fun deleteUserDataAndAuth(
        user: FirebaseUser,
        onComplete: (Boolean, Exception?) -> Unit
    ) {
        val userDocument = db.collection("users").document(user.uid)

        fun deleteNextConversationBatch() {
            userDocument.collection("conversations")
                .limit(400)
                .get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot.isEmpty) {
                        userDocument.delete()
                            .addOnSuccessListener {
                                user.delete()
                                    .addOnSuccessListener {
                                        // MainActivity clears local caches and creates a fresh guest.
                                        auth.signOut()
                                        onComplete(true, null)
                                    }
                                    .addOnFailureListener { onComplete(false, it) }
                            }
                            .addOnFailureListener { onComplete(false, it) }
                    } else {
                        val batch = db.batch()
                        snapshot.documents.forEach { document ->
                            batch.delete(document.reference)
                        }
                        batch.commit()
                            .addOnSuccessListener { deleteNextConversationBatch() }
                            .addOnFailureListener { onComplete(false, it) }
                    }
                }
                .addOnFailureListener { onComplete(false, it) }
        }

        deleteNextConversationBatch()
    }

    fun saveConversation(uid: String, conversation: JaneCloudConversation) {
        val messages = conversation.messages.takeLast(50).map {
            mapOf("role" to it.role, "content" to it.content.take(4000))
        }
        val data = mapOf(
            "title" to conversation.title.take(100),
            "updatedAt" to conversation.updatedAt,
            "messages" to messages
        )
        db.collection("users").document(uid)
            .collection("conversations").document(conversation.id)
            .set(data, SetOptions.merge())
            .addOnFailureListener { error ->
                android.util.Log.w("JaneFirebase", "conversation_save_failed", error)
            }
    }

    fun loadConversations(
        uid: String,
        onComplete: (List<JaneCloudConversation>?, Exception?) -> Unit
    ) {
        db.collection("users").document(uid)
            .collection("conversations")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(30)
            .get()
            .addOnSuccessListener { snapshot ->
                val conversations = snapshot.documents.mapNotNull { document ->
                    val savedMessages = document.get("messages") as? List<*> ?: emptyList<Any>()
                    val parsedMessages = savedMessages.mapNotNull { item ->
                        val fields = item as? Map<*, *> ?: return@mapNotNull null
                        val role = fields["role"] as? String ?: return@mapNotNull null
                        val content = fields["content"] as? String ?: return@mapNotNull null
                        if (role !in setOf("user", "assistant") || content.isBlank()) null
                        else JaneCloudMessage(role, content)
                    }
                    if (parsedMessages.isEmpty()) return@mapNotNull null
                    JaneCloudConversation(
                        id = document.id,
                        title = document.getString("title") ?: "Conversation",
                        messages = parsedMessages,
                        updatedAt = document.getLong("updatedAt") ?: 0L
                    )
                }
                onComplete(conversations, null)
            }
            .addOnFailureListener { error -> onComplete(null, error) }
    }

    private fun saveProfile(user: FirebaseUser) {
        val data = mapOf(
            "uid" to user.uid,
            "email" to (user.email ?: ""),
            "displayName" to (user.displayName ?: ""),
            "isAnonymous" to user.isAnonymous,
            "lastSeenAt" to System.currentTimeMillis()
        )
        db.collection("users").document(user.uid)
            .set(data, SetOptions.merge())
            .addOnFailureListener { error ->
                android.util.Log.w("JaneFirebase", "profile_save_failed", error)
            }
    }
}
