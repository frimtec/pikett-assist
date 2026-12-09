package com.github.frimtec.android.pikettassist.ui.settings;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.github.frimtec.android.pikettassist.PAssistApplication;
import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.state.ApplicationPreferences;
import com.github.frimtec.android.pikettassist.ui.common.CardIcons;

import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * List of the custom state card definitions, in display order.
 * The list operations are in {@link CustomStateCardForm}.
 */
public class CustomStateCardsFragment extends Fragment {

  private static final DiffUtil.ItemCallback<CustomStateCard> CARD_DIFF = new DiffUtil.ItemCallback<>() {
    @Override
    public boolean areItemsTheSame(@NonNull CustomStateCard oldItem, @NonNull CustomStateCard newItem) {
      return oldItem.id().equals(newItem.id());
    }

    @Override
    public boolean areContentsTheSame(@NonNull CustomStateCard oldItem, @NonNull CustomStateCard newItem) {
      return oldItem.equals(newItem);
    }
  };

  private final CardAdapter adapter = new CardAdapter();
  private TextView emptyView;
  private Button addButton;
  private Button addFromCatalogButton;

  public CustomStateCardsFragment() {
    super(R.layout.custom_state_cards_fragment);
  }

  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
    super.onViewCreated(view, savedInstanceState);
    this.emptyView = view.findViewById(R.id.custom_state_cards_empty);
    this.addButton = view.findViewById(R.id.custom_state_cards_add);
    this.addFromCatalogButton = view.findViewById(R.id.custom_state_cards_add_from_catalog);
    RecyclerView list = view.findViewById(R.id.custom_state_cards_list);
    list.setLayoutManager(new LinearLayoutManager(requireContext()));
    list.setAdapter(this.adapter);
    this.addButton.setOnClickListener(v -> startActivity(CustomStateCardEditActivity.newCardIntent(requireContext())));
    this.addFromCatalogButton.setOnClickListener(v -> startActivity(CardCatalogActivity.newIntent(requireContext())));
  }

  @Override
  public void onResume() {
    super.onResume();
    // the editor may have changed the cards
    showCards(ApplicationPreferences.instance().getCustomStateCards(requireContext()));
  }

  private void showCards(List<CustomStateCard> cards) {
    this.adapter.submitList(cards);
    this.emptyView.setVisibility(cards.isEmpty() ? View.VISIBLE : View.GONE);
    boolean canAdd = CustomStateCardForm.canAdd(cards);
    this.addButton.setEnabled(canAdd);
    this.addFromCatalogButton.setEnabled(canAdd);
  }

  private void update(UnaryOperator<List<CustomStateCard>> change) {
    Context context = requireContext();
    ApplicationPreferences preferences = ApplicationPreferences.instance();
    List<CustomStateCard> cards = change.apply(preferences.getCustomStateCards(context));
    preferences.setCustomStateCards(context, cards);
    showCards(cards);
  }

  private void edit(String cardId) {
    startActivity(CustomStateCardEditActivity.editIntent(requireContext(), cardId));
  }

  private void setEnabled(String cardId, boolean enabled) {
    update(cards -> CustomStateCardForm.setEnabled(cards, cardId, enabled));
    PAssistApplication.getCustomStateCardService().invalidate(cardId);
  }

  private void duplicate(String cardId) {
    String titleSuffix = " " + getString(R.string.custom_state_cards_copy_suffix);
    update(cards -> CustomStateCardForm.duplicate(cards, cardId, UUID.randomUUID().toString(), titleSuffix));
  }

  private void confirmDelete(CustomStateCard card) {
    new AlertDialog.Builder(requireContext())
        .setTitle(R.string.general_are_you_sure)
        .setMessage(getString(R.string.custom_state_cards_delete_message, card.title()))
        .setPositiveButton(R.string.general_yes, (dialog, which) -> {
          update(cards -> CustomStateCardForm.delete(cards, card.id()));
          PAssistApplication.getCustomStateCardService().invalidate(card.id());
        })
        .setNegativeButton(R.string.general_no, null)
        .show();
  }

  private void showMenu(View anchor, CustomStateCard card) {
    Context context = requireContext();
    List<CustomStateCard> cards = ApplicationPreferences.instance().getCustomStateCards(context);
    PopupMenu popup = new PopupMenu(context, anchor);
    popup.inflate(R.menu.custom_state_card_item_menu);
    Menu menu = popup.getMenu();
    menu.findItem(R.id.custom_state_card_duplicate).setEnabled(CustomStateCardForm.canAdd(cards));
    menu.findItem(R.id.custom_state_card_move_up).setEnabled(CustomStateCardForm.canMoveUp(cards, card.id()));
    menu.findItem(R.id.custom_state_card_move_down).setEnabled(CustomStateCardForm.canMoveDown(cards, card.id()));
    popup.setOnMenuItemClickListener(item -> {
      int itemId = item.getItemId();
      if (itemId == R.id.custom_state_card_edit) {
        edit(card.id());
      } else if (itemId == R.id.custom_state_card_duplicate) {
        duplicate(card.id());
      } else if (itemId == R.id.custom_state_card_move_up) {
        update(current -> CustomStateCardForm.moveUp(current, card.id()));
      } else if (itemId == R.id.custom_state_card_move_down) {
        update(current -> CustomStateCardForm.moveDown(current, card.id()));
      } else if (itemId == R.id.custom_state_card_delete) {
        confirmDelete(card);
      } else {
        return false;
      }
      return true;
    });
    popup.show();
  }

  private final class CardAdapter extends ListAdapter<CustomStateCard, CardViewHolder> {

    private CardAdapter() {
      super(CARD_DIFF);
    }

    @NonNull
    @Override
    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
      return new CardViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.custom_state_card_item, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
      holder.bind(getItem(position));
    }
  }

  private final class CardViewHolder extends RecyclerView.ViewHolder {

    private final ImageView icon;
    private final TextView title;
    private final TextView host;
    private final CompoundButton enabled;
    private final View menu;

    private CardViewHolder(View itemView) {
      super(itemView);
      this.icon = itemView.findViewById(R.id.custom_state_card_item_icon);
      this.title = itemView.findViewById(R.id.custom_state_card_item_title);
      this.host = itemView.findViewById(R.id.custom_state_card_item_host);
      this.enabled = itemView.findViewById(R.id.custom_state_card_item_enabled);
      this.menu = itemView.findViewById(R.id.custom_state_card_item_menu);
    }

    private void bind(CustomStateCard card) {
      this.icon.setImageResource(CardIcons.drawable(card.icon()));
      this.title.setText(card.title());
      this.host.setText(CustomStateCardForm.host(card.url()));
      // no listener while the switch is set from the card
      this.enabled.setOnCheckedChangeListener(null);
      this.enabled.setChecked(card.enabled());
      this.enabled.setOnCheckedChangeListener((button, checked) -> setEnabled(card.id(), checked));
      this.itemView.setOnClickListener(v -> edit(card.id()));
      this.menu.setOnClickListener(v -> showMenu(v, card));
    }
  }
}
