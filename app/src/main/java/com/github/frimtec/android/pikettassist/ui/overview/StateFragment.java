package com.github.frimtec.android.pikettassist.ui.overview;

import static android.app.Activity.RESULT_OK;
import static android.widget.ExpandableListView.getPackedPositionGroup;
import static com.github.frimtec.android.pikettassist.service.system.Feature.SETTING_BATTERY_OPTIMIZATION_OFF;
import static com.github.frimtec.android.pikettassist.service.system.Feature.SETTING_DRAW_OVERLAYS;
import static com.github.frimtec.android.pikettassist.service.system.Feature.SETTING_SCHEDULE_EXACT_ALARM;
import static com.github.frimtec.android.pikettassist.ui.common.DurationFormatter.UnitNameProvider.siFormatter;
import static com.github.frimtec.android.pikettassist.ui.common.DurationFormatter.toDurationString;
import static com.github.frimtec.android.pikettassist.ui.overview.State.TrafficLight.RED;
import static com.github.frimtec.android.pikettassist.ui.overview.State.TrafficLight.YELLOW;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Pair;
import android.view.ContextMenu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ExpandableListView;
import android.widget.ExpandableListView.ExpandableListContextMenuInfo;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.frimtec.android.pikettassist.PAssistApplication;
import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.Contact;
import com.github.frimtec.android.pikettassist.domain.ContactPerson;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.OnOffState;
import com.github.frimtec.android.pikettassist.domain.Shift;
import com.github.frimtec.android.pikettassist.domain.ShiftState;
import com.github.frimtec.android.pikettassist.domain.TestAlarm;
import com.github.frimtec.android.pikettassist.domain.TestAlarmContext;
import com.github.frimtec.android.pikettassist.service.AlertService;
import com.github.frimtec.android.pikettassist.service.ContactPersonService;
import com.github.frimtec.android.pikettassist.service.OperationsCenterContactService;
import com.github.frimtec.android.pikettassist.service.ShiftService;
import com.github.frimtec.android.pikettassist.service.SmsListener;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardService;
import com.github.frimtec.android.pikettassist.service.dao.AlertDao;
import com.github.frimtec.android.pikettassist.service.dao.ContactRepository;
import com.github.frimtec.android.pikettassist.service.dao.TestAlarmDao;
import com.github.frimtec.android.pikettassist.service.system.BatteryService;
import com.github.frimtec.android.pikettassist.service.system.Feature;
import com.github.frimtec.android.pikettassist.service.system.InternetAvailabilityService;
import com.github.frimtec.android.pikettassist.service.system.NotificationService;
import com.github.frimtec.android.pikettassist.service.system.SignalStrengthService;
import com.github.frimtec.android.pikettassist.state.ApplicationPreferences;
import com.github.frimtec.android.pikettassist.state.ApplicationState;
import com.github.frimtec.android.pikettassist.ui.FragmentPosition;
import com.github.frimtec.android.pikettassist.ui.common.AbstractExpandableListAdapter;
import com.github.frimtec.android.pikettassist.ui.common.AbstractListFragment;
import com.github.frimtec.android.pikettassist.ui.settings.CustomStateCardEditActivity;
import com.github.frimtec.android.pikettassist.ui.settings.SettingsActivity;
import com.github.frimtec.android.securesmsproxyapi.SecureSmsProxyFacade;
import com.github.frimtec.android.securesmsproxyapi.SecureSmsProxyFacade.Installation;
import com.github.frimtec.android.securesmsproxyapi.Sms;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class StateFragment extends AbstractListFragment<State, State> {

  public static final int REGISTER_SMS_ADAPTER_REQUEST_CODE = 1000;
  private static final int NOT_FOUND = -1;

  public interface BillingAccess {

    boolean isDonationReminderAppropriate();

    void showDonationDialog();
  }

  private static final String DATE_TIME_FORMAT = "dd.MM.yy\nHH:mm:ss";
  private static final String TAG = "StateFragment";
  /**
   * Interval at which the shown custom state cards are checked for a due fetch while the tab is visible.
   */
  private static final long CUSTOM_CARD_TICK_MILLIS = 5_000;

  private final Random random = new Random(System.currentTimeMillis());

  private AlertService alertService;
  private SecureSmsProxyFacade s2msp;
  private BillingAccess billingAccess;

  private SignalStrengthService signalStrengthService;
  private InternetAvailabilityService internetAvailabilityService;
  private final AlertDao alertDao;
  private final TestAlarmDao testAlarmDao;
  private OperationsCenterContactService operationsCenterContactService;
  private ContactPersonService contactPersonService;

  private final CustomStateCardService customStateCardService;
  private final Handler customCardTicker = new Handler(Looper.getMainLooper());
  private final Runnable customCardTick = this::onCustomCardTick;
  /**
   * Custom state cards of the current list, set by each refresh.
   */
  private List<CustomStateCard> shownCustomCards = Collections.emptyList();
  /**
   * Whether the button that leads to the custom state card settings is shown, set by each refresh.
   * It is hidden while on-call and while the regular states are not shown.
   */
  private boolean addCardButtonVisible;

  ActivityResultLauncher<Intent> phoneNumberSelectionLauncher;

  Pair<ActivityResultLauncher<Intent>, AtomicReference<String>> phoneNumberSelectionLauncher2;

  public StateFragment() {
    this(new AlertDao(), new TestAlarmDao(), PAssistApplication.getCustomStateCardService());
  }

  @SuppressLint("ValidFragment")
  StateFragment(AlertDao alertDao, TestAlarmDao testAlarmDao, CustomStateCardService customStateCardService) {
    super(FragmentPosition.STATE);
    this.alertDao = alertDao;
    this.testAlarmDao = testAlarmDao;
    this.customStateCardService = customStateCardService;
  }

  public void initializeBillingAccess(BillingAccess billingAccess) {
    this.billingAccess = billingAccess;
  }

  @Override
  public void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    Context context = requireContext();
    this.alertService = new AlertService(context);
    this.s2msp = SecureSmsProxyFacade.instance(context);
    this.signalStrengthService = new SignalStrengthService(context);
    this.internetAvailabilityService = new InternetAvailabilityService(context);
    this.operationsCenterContactService = new OperationsCenterContactService(context);
    this.contactPersonService = new ContactPersonService(context);

    Arrays.stream(Feature.values()).forEach(feature -> feature.registerFragment(this));
    phoneNumberSelectionLauncher = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(),
        result -> {
          if (result.getResultCode() == RESULT_OK) {
            Intent data = result.getData();
            if (data != null) {
              Contact contact = this.operationsCenterContactService.getContactFromUri(data.getData());
              ApplicationPreferences.instance().setOperationsCenterContactReference(context, contact.reference());
            }
          }
        }
    );
    phoneNumberSelectionLauncher2 = Pair.create(registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(),
        result -> {
          if (result.getResultCode() == RESULT_OK) {
            Intent data = result.getData();
            if (data != null) {
              Optional<Contact> contact = ContactRepository.create(context).getContact(data.getData());
              contact.ifPresent(personContact -> {
                String nickname = phoneNumberSelectionLauncher2.second.get();
                ApplicationState applicationState = ApplicationState.instance();
                applicationState.loadContact(personContact.reference().id())
                    .ifPresent(person -> applicationState.saveContact(person, nickname));
              });
            }
          }
        }
    ), new AtomicReference<>());
  }

  @Override
  public void onResume() {
    // the configured subscription may have been changed
    Context context = requireContext();
    this.signalStrengthService = new SignalStrengthService(context);
    super.onResume();
    // the refresh in super.onResume() has set the shown cards
    fetchDueCustomCards();
    if (ApplicationPreferences.instance().getCustomStateCards(context).stream().anyMatch(CustomStateCard::enabled)) {
      this.customCardTicker.postDelayed(this.customCardTick, CUSTOM_CARD_TICK_MILLIS);
    }
  }

  @Override
  public void onPause() {
    // no fetch while the tab is not visible
    this.customCardTicker.removeCallbacks(this.customCardTick);
    super.onPause();
  }

  @Override
  protected void onPullToRefresh() {
    this.shownCustomCards.forEach(this::refreshCustomCard);
  }

  private void onCustomCardTick() {
    fetchDueCustomCards();
    this.customCardTicker.postDelayed(this.customCardTick, CUSTOM_CARD_TICK_MILLIS);
  }

  /**
   * Must not be called from the list refresh: a completed fetch refreshes the list.
   */
  private void fetchDueCustomCards() {
    if (!this.shownCustomCards.isEmpty()) {
      this.customStateCardService.refreshDue(this.shownCustomCards, this::refreshIfResumed);
    }
  }

  private void refreshCustomCard(CustomStateCard card) {
    this.customStateCardService.refresh(card, this::refreshIfResumed);
  }

  private void editCustomCard(CustomStateCard card) {
    startActivity(CustomStateCardEditActivity.editIntent(requireContext(), card.id()));
  }

  private void refreshIfResumed() {
    if (isAdded() && isResumed()) {
      refresh();
    }
  }

  @Override
  protected Optional<View.OnClickListener> addAction() {
    return Optional.of(view -> startActivity(SettingsActivity.customStateCardsIntent(requireContext())));
  }

  @Override
  protected boolean isAddButtonVisible() {
    return this.addCardButtonVisible;
  }

  @Override
  protected void configureListView(ExpandableListView listView) {
    listView.setClickable(true);
    listView.setOnGroupClickListener((parent, v, groupPosition, id) -> {
      State selectedState = getGroup(groupPosition).key();
      if (!selectedState.getChildStates().isEmpty()) {
        return false;
      }
      selectedState.onClickAction(getContext());
      return true;
    });
    listView.setOnChildClickListener((parent, v, groupPosition, childPosition, id) -> {
      State selectedState = getGroup(groupPosition).items().get(childPosition);
      selectedState.onClickAction(getContext());
      return true;
    });
    registerForContextMenu(listView);
    listView.setGroupIndicator(null);
  }

  @Override
  protected void changeExpandedGroupsPreferences(Function<Set<State>, Set<State>> transformer) {
    Set<State> states = new HashSet<>();
    transformer.apply(states);
    ApplicationPreferences.instance().setTestAlarmStatesExpanded(getContext(), !states.isEmpty());
  }

  @Override
  protected Set<Integer> getExpandedGroups() {
    if (!ApplicationPreferences.instance().isTestAlarmStatesExpanded(getContext())) {
      return Collections.emptySet();
    }

    int pos = IntStream.range(0, getGroupCount())
        .boxed()
        .filter(i -> {
          State group = getGroup(i).key();
          return group.getClass().equals(TestAlarmState.class) && !group.getChildStates().isEmpty();
        }).findFirst().orElse(NOT_FOUND);
    if (pos == NOT_FOUND) {
      return Collections.emptySet();
    }
    return Set.of(pos);
  }

  protected AbstractExpandableListAdapter<State, State> createAdapter() {
    List<State> states = new LinkedList<>();
    this.shownCustomCards = Collections.emptyList();
    this.addCardButtonVisible = false;
    Optional<Feature> missingPermission = Arrays.stream(Feature.values())
        .filter(Feature::isPermissionType)
        .filter(set -> !set.isApproveRequired(getContext()))
        .findFirst();

    boolean missingPermissions = missingPermission.isPresent();
    if (missingPermissions) {
      Feature permission = missingPermission.get();
      if (permission.isSensitive()) {
        states.add(new State(R.drawable.ic_warning_24dp, getString(R.string.state_fragment_permissions), getString(permission.getNameResourceId()), null, RED) {
          @Override
          public void onClickAction(Context context) {
            permission.request(context);
          }
        });
      } else {
        permission.request(getContext());
      }
    }

    boolean canDrawOverlays = SETTING_DRAW_OVERLAYS.isAllowed(getContext());
    if (!canDrawOverlays) {
      states.add(new State(R.drawable.ic_settings_24dp, getString(R.string.state_fragment_draw_overlays), getString(R.string.state_off), null, RED) {
        @Override
        public void onClickAction(Context context) {
          SETTING_DRAW_OVERLAYS.request(context);
        }
      });
    }

    boolean canScheduleExactAlarms = SETTING_SCHEDULE_EXACT_ALARM.isAllowed(getContext());
    if (!canScheduleExactAlarms) {
      states.add(new State(R.drawable.ic_baseline_access_alarm_24, getString(R.string.state_fragment_schedule_exact_alarm), getString(R.string.state_off), null, RED) {
        @Override
        public void onClickAction(Context context) {
          SETTING_SCHEDULE_EXACT_ALARM.request(context);
        }
      });
    }

    if (!SETTING_BATTERY_OPTIMIZATION_OFF.isAllowed(getContext())) {
      states.add(new State(R.drawable.ic_battery_alert_24dp, getString(R.string.state_fragment_battery_optimization), getString(R.string.state_on), null, YELLOW) {
        @Override
        public void onClickAction(Context context) {
          SETTING_BATTERY_OPTIMIZATION_OFF.request(context);
        }
      });
    }

    if (!missingPermissions && canDrawOverlays && canScheduleExactAlarms) {
      regularStates(states);
    }
    return new StateExpandableListAdapter(getContext(), new ArrayList<>(states));
  }

  private void regularStates(List<State> states) {
    Installation smsAdapterInstallation = this.s2msp.getInstallation();
    Contact operationsCenterContact = this.operationsCenterContactService.getOperationsCenterContact();
    Set<String> operationsCenterPhoneNumbers = this.operationsCenterContactService.getPhoneNumbers(operationsCenterContact);
    ShiftService shiftService = new ShiftService(getContext());
    BatteryService batteryService = new BatteryService(getContext());
    NotificationService notificationService = new NotificationService(getContext());
    boolean pikettStateManuallyOn = ApplicationState.instance().getPikettStateManuallyOn();
    ShiftState shiftState = shiftService.getShiftState();
    this.addCardButtonVisible = !shiftState.isOn();
    Instant now = Shift.now();
    Duration prePostRunTime = ApplicationPreferences.instance().getPrePostRunTime(getContext());
    Optional<Shift> currentOrNextShift = shiftService.findCurrentOrNextShift(now);
    boolean needsInternetSupervision = ApplicationPreferences.instance().getAlertConfirmMethod(getContext()).isInternet() && shiftState.isOn();
    StateContext stateContext = new StateContext(
        this,
        getContext(),
        this::refresh,
        () -> this.s2msp.register(getActivity(), REGISTER_SMS_ADAPTER_REQUEST_CODE, operationsCenterPhoneNumbers, SmsListener.class),
        () -> this.s2msp.sendSms(new Sms(SecureSmsProxyFacade.PHONE_NUMBER_LOOPBACK, ":-)"), ApplicationState.instance().getSmsAdapterSecret()),
        () -> this.alertService.confirmAlert(),
        () -> this.alertService.closeAlert(),
        () -> this.billingAccess.showDonationDialog(),
        smsAdapterInstallation,
        s2msp.areSmsPermissionsGranted(),
        shiftState,
        currentOrNextShift.map(shift -> toDuration(pikettStateManuallyOn, shiftState, shift, now, prePostRunTime)).orElse(""),
        this.alertDao.getAlertState(),
        pikettStateManuallyOn,
        !(operationsCenterPhoneNumbers.isEmpty() || s2msp.isAllowed(operationsCenterPhoneNumbers)),
        this.signalStrengthService.getSignalStrength(),
        ApplicationPreferences.instance().getSuperviseSignalStrength(getContext()),
        this.signalStrengthService.getNetworkOperatorName(),
        operationsCenterContact,
        operationsCenterPhoneNumbers,
        batteryService.batteryStatus(),
        needsInternetSupervision ? this.internetAvailabilityService.getInternetAvailability() : InternetAvailabilityService.InternetAvailability.NONE
    );
    states.add(new SmsAdapterState(stateContext));
    if (notificationService.isDoNotDisturbEnabled()) {
      states.add(new DoNotDisturbState(stateContext));
    }
    states.add(new OperationsCenterState(stateContext, phoneNumberSelectionLauncher));
    this.shownCustomCards = CustomState.shownCards(ApplicationPreferences.instance().getCustomStateCards(getContext()), shiftState.isOn());
    this.shownCustomCards.forEach(card -> states.add(new CustomState(
        stateContext,
        card,
        this.customStateCardService.getResult(card.id()),
        () -> refreshCustomCard(card),
        () -> editCustomCard(card)
    )));
    Optional<List<String>> partners = currentOrNextShift.map(Shift::getPartners);
    if (shiftState.isOn() && partners.isPresent()) {
      List<String> pairAliases = partners.get();
      Map<String, ContactPerson> contactPersonsByAliases = this.contactPersonService.findContactPersonsByAliases(new HashSet<>(pairAliases));
      pairAliases.forEach(pair -> states.add(new PartnerState(stateContext, pair, Objects.requireNonNull(contactPersonsByAliases.getOrDefault(pair, new ContactPerson(pair, true))), phoneNumberSelectionLauncher2)));
    }
    states.addAll(Arrays.asList(
        new OnCallState(stateContext),
        new AlarmState(stateContext),
        new SignalStrengthState(stateContext)
    ));
    if (needsInternetSupervision) {
      states.add(new InternetState(stateContext));
    }
    states.add(new BatteryState(stateContext));
    if (ApplicationPreferences.instance().getTestAlarmEnabled(getContext())) {
      Map<TestAlarmContext, TestAlarm> allTestAlarms = this.testAlarmDao.loadAll().stream().collect(Collectors.toMap(
          TestAlarm::context,
          testAlarm -> testAlarm
      ));
      List<TestAlarmState> testAlarmStates = ApplicationPreferences.instance().getSupervisedTestAlarms(getContext()).stream()
          .sorted(Comparator.comparing(TestAlarmContext::context))
          .map(testAlarmContext -> {
            TestAlarm testAlarm = Objects.requireNonNull(
                allTestAlarms.getOrDefault(
                    testAlarmContext,
                    new TestAlarm(testAlarmContext, null, OnOffState.OFF, "", ""))
            );
            return new TestAlarmState(
                stateContext,
                new TestAlarmStateContext(stateContext, testAlarm, formatDateTime(testAlarm.receivedTime()))
            );
          }).collect(Collectors.toList());

      if (testAlarmStates.size() == 1) {
        states.addAll(testAlarmStates);
      } else if (testAlarmStates.size() > 1) {
        Instant oldestReceivedTime = allTestAlarms.values().stream()
            .map(TestAlarm::receivedTime)
            .filter(Objects::nonNull)
            .min(Comparator.naturalOrder())
            .orElse(null);
        states.add(new TestAlarmState(
            stateContext,
            new TestAlarmStateContext(
                stateContext,
                new TestAlarm(
                    new TestAlarmContext(String.format(Locale.getDefault(), getString(R.string.title_test_alarms) + " (%d)", testAlarmStates.size())),
                    oldestReceivedTime,
                    OnOffState.ON,
                    "",
                    null
                ),
                formatDateTime(oldestReceivedTime)
            ),
            testAlarmStates
        ));
      }
    }

    if (billingAccess != null) {
      if (billingAccess.isDonationReminderAppropriate()) {
        DonationState donationState = new DonationState(stateContext);
        states.add(this.random.nextInt(states.size() + 1), donationState);
      }
    } else {
      Log.w(TAG, "BillingAccess is null");
    }
  }

  private String toDuration(boolean pikettStateManuallyOn, ShiftState shiftState, Shift currentOrNextShift, Instant now, Duration prePostRunTime) {
    return pikettStateManuallyOn ? "" : String.format("(%s)%s",
        toDurationString(Duration.between(now, shiftState.isOn() ? currentOrNextShift.getEndTime(prePostRunTime) : currentOrNextShift.getStartTime(prePostRunTime)), siFormatter()),
        shiftState.getShift().map(shift -> "\n" + shift.getTitle()).orElse("")
    );
  }

  private String formatDateTime(Instant time) {
    return time != null ?
        LocalDateTime.ofInstant(time, ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(StateFragment.DATE_TIME_FORMAT, Locale.getDefault())) : "";
  }

  @Override
  public void onCreateContextMenu(@NonNull ContextMenu menu, @NonNull View view, ContextMenu.ContextMenuInfo menuInfo) {
    ExpandableListContextMenuInfo info = (ExpandableListContextMenuInfo) menuInfo;
    State selectedItem = getGroup(getPackedPositionGroup(info.packedPosition)).key();
    selectedItem.onCreateContextMenu(getContext(), menu);
  }

  @Override
  public boolean onFragmentContextItemSelected(MenuItem item) {
    ExpandableListContextMenuInfo info = (ExpandableListContextMenuInfo) item.getMenuInfo();
    if (info == null) {
      Log.w(TAG, "No menu item was selected");
      return false;
    }
    State selectedItem = getGroup(getPackedPositionGroup(info.packedPosition)).key();
    return selectedItem.onContextItemSelected(getContext(), item);
  }

}
