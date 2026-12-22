import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { SimulatedMessageRequest } from '../api/schema'
import { Checkbox, Dialog, Field, fieldError, FormError, primaryButton, Select, TextArea } from '../components/ui'

/** Writes as if from a client, for as long as Instagram, WhatsApp and SMS are not connected. */
export function SimulationDialog({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [message, setMessage] = useState<SimulatedMessageRequest>({
    channel: 'INSTAGRAM',
    sender: '',
    text: '',
    photo: false,
  })
  const send = useMutation({
    mutationFn: () => api.post('/api/channel-simulation', message),
    onSuccess: () => {
      onClose()
      return queryClient.invalidateQueries({ queryKey: ['conversations'] })
    },
  })

  return (
    <Dialog title={t('inbox.simulation.open')} onClose={onClose}>
      <form
        className="space-y-5"
        onSubmit={(event: FormEvent) => {
          event.preventDefault()
          send.mutate()
        }}
      >
        <Select
          label={t('inbox.channel')}
          value={message.channel}
          onChange={(event) =>
            setMessage({
              ...message,
              channel: event.target.value as SimulatedMessageRequest['channel'],
              photo: message.photo && event.target.value !== 'SMS',
            })
          }
        >
          <option value="INSTAGRAM">{t('inbox.channels.INSTAGRAM')}</option>
          <option value="WHATSAPP">{t('inbox.channels.WHATSAPP')}</option>
          <option value="SMS">{t('inbox.channels.SMS')}</option>
        </Select>
        <Field
          label={t(message.channel === 'INSTAGRAM' ? 'inbox.simulation.account' : 'inbox.simulation.phone')}
          hint={t('inbox.simulation.senderHint')}
          required
          maxLength={100}
          value={message.sender}
          error={fieldError(send.error, 'sender')}
          onChange={(event) => setMessage({ ...message, sender: event.target.value })}
        />
        <TextArea
          label={t('inbox.simulation.text')}
          required={!message.photo}
          maxLength={1000}
          value={message.text}
          error={fieldError(send.error, 'text')}
          onChange={(event) => setMessage({ ...message, text: event.target.value })}
        />
        {message.channel !== 'SMS' && (
          <Checkbox
            label={t('inbox.simulation.photo')}
            checked={message.photo ?? false}
            onChange={(photo) => setMessage({ ...message, photo })}
          />
        )}
        <FormError error={send.error} />
        <button type="submit" className={primaryButton} disabled={send.isPending}>
          {t('inbox.send')}
        </button>
      </form>
    </Dialog>
  )
}
