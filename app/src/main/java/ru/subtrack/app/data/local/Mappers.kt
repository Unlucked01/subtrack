package ru.subtrack.app.data.local

import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import java.time.LocalDate

fun SubscriptionEntity.toModel(): Subscription = Subscription(
    id = id,
    preset = ServicePreset.valueOf(preset),
    name = name,
    planName = planName,
    amountMinor = amountMinor,
    currency = CurrencyCode.valueOf(currency),
    billingPeriod = BillingPeriod.valueOf(billingPeriod),
    cycleStartDate = LocalDate.parse(cycleStartDate),
    paidUntil = LocalDate.parse(paidUntil),
    billingAnchorDay = billingAnchorDay,
    recipientNote = recipientNote,
    remind3Days = remind3Days,
    remind1Day = remind1Day,
    remindOnDueDate = remindOnDueDate,
    createdAtEpochMillis = createdAtEpochMillis,
)

fun Subscription.toEntity(): SubscriptionEntity = SubscriptionEntity(
    id = id,
    preset = preset.name,
    name = name,
    planName = planName,
    amountMinor = amountMinor,
    currency = currency.name,
    billingPeriod = billingPeriod.name,
    cycleStartDate = cycleStartDate.toString(),
    paidUntil = paidUntil.toString(),
    billingAnchorDay = billingAnchorDay,
    recipientNote = recipientNote,
    remind3Days = remind3Days,
    remind1Day = remind1Day,
    remindOnDueDate = remindOnDueDate,
    createdAtEpochMillis = createdAtEpochMillis,
)

fun PaymentEventEntity.toModel(): PaymentEvent = PaymentEvent(
    id = id,
    subscriptionId = subscriptionId,
    paidAtEpochMillis = paidAtEpochMillis,
    amountMinor = amountMinor,
    currency = CurrencyCode.valueOf(currency),
    periodStart = LocalDate.parse(periodStart),
    periodEnd = LocalDate.parse(periodEnd),
)

fun PaymentEvent.toEntity(): PaymentEventEntity = PaymentEventEntity(
    id = id,
    subscriptionId = subscriptionId,
    paidAtEpochMillis = paidAtEpochMillis,
    amountMinor = amountMinor,
    currency = currency.name,
    periodStart = periodStart.toString(),
    periodEnd = periodEnd.toString(),
)
