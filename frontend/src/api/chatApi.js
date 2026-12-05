import client from './client'

/**
 * Chat with the ProLoop assistant. Quick actions and ordinary messages are handled by backend rules (no AI key needed).
 * Every call returns { sessionId, reply, cards, fitReport, filters, selected, needsSelection, suggestedActions, usedAi }.
 */
export const sendChatMessage = (data) => client.post('/chat', data)          // { sessionId?, message, selectedListingId? }
export const sendChatAction = (data) => client.post('/chat/actions', data)   // { action, sessionId?, listingId? }
export const getChatTranscript = (id) => client.get(`/chat/sessions/${id}`)
export const deleteChatSession = (id) => client.delete(`/chat/sessions/${id}`)
