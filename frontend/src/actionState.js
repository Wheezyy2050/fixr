/*
 * Pure rules for the provider "action needed" system. Everything is derived
 * from the existing API payloads: open jobs carry `trade`, bookings carry
 * `status` + `jobStatus`, and conversations/notifications carry unread counts.
 */

const CLOSED_BOOKING = ['DECLINED', 'CANCELLED', 'DISPUTED']
const CLOSED_JOB = ['COMPLETED', 'CANCELLED', 'DISPUTED']

/* The next thing the provider must do on a booking, or null when it waits on the customer. */
export function bookingAction(booking) {
  if (!booking) return null
  if (CLOSED_BOOKING.includes(booking.status)) return null
  if (CLOSED_JOB.includes(booking.jobStatus)) return null

  if (booking.status === 'PENDING') {
    return {
      key: 'respond',
      label: 'Accept, decline or send a quote',
      cta: 'Respond',
    }
  }
  if (booking.status === 'ACCEPTED') {
    if (booking.jobStatus === 'IN_PROGRESS') {
      return {
        key: 'complete',
        label: 'Finish the job with the customer PIN',
        cta: 'Finish job',
      }
    }
    if (booking.jobStatus === 'ON_THE_WAY') {
      return { key: 'start', label: 'Start the work', cta: 'Open request' }
    }
    return {
      key: 'head-out',
      label: 'Head out or start the job',
      cta: 'Open request',
    }
  }
  /* QUOTED: the customer has to accept or decline, so nothing to do here. */
  return null
}

export function openJobMatches(job, trades = []) {
  return trades.includes(job.trade)
}

export function summarizeProviderActions({
  bookings = [],
  openJobs = [],
  trades = [],
  unreadMessages = 0,
  unreadNotifications = 0,
  canActOnJob = () => true,
}) {
  const matchingJobs = openJobs.filter((job) => openJobMatches(job, trades))
  const actionableJobs = matchingJobs.filter((job) => canActOnJob(job))
  const blockedJobs = matchingJobs.filter((job) => !canActOnJob(job))
  const otherJobs = openJobs.filter((job) => !openJobMatches(job, trades))
  const actionableBookings = bookings.filter((booking) => bookingAction(booking) !== null)
  const requestActions = actionableBookings.length + unreadMessages
  const openJobActions = actionableJobs.length
  const homeActions = requestActions + openJobActions + unreadNotifications

  return {
    matchingJobs,
    actionableJobs,
    blockedJobs,
    otherJobs,
    actionableBookings,
    requestActions,
    openJobActions,
    homeActions,
  }
}
